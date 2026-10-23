package dev.xiaoye.doraemon.client.portal;

import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.platform.NativeImage;
import dev.xiaoye.doraemon.network.PortalNetwork;
import io.netty.buffer.Unpooled;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.*;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.*;
import net.minecraft.world.phys.Vec3;
import java.util.*;

/** Isolated client world. Its chunks, light engine and entity proxies never mutate the active play world. */
final class PortalScene implements AutoCloseable {
    final ClientLevel level;
    final PortalNetwork.Start start;
    final int baseY;
    final Map<ChunkPos,PortalMesh> meshes=new HashMap<>();
    final Map<Integer,Entity> actors=new HashMap<>();
    private final Map<Integer,Vec3> positions=new HashMap<>();
    private final Map<ChunkPos,Integer> hashes=new HashMap<>();
    private final LinkedHashSet<ChunkPos> dirty=new LinkedHashSet<>();
    final DynamicTexture lightmap;
    long lastPacket=System.nanoTime();
    PortalScene(PortalNetwork.Start start) {
        this.start=start;
        var mc=Minecraft.getInstance();var connection=Objects.requireNonNull(mc.getConnection());
        var type=connection.registryAccess().registryOrThrow(Registries.DIMENSION_TYPE)
                .getHolderOrThrow(ResourceKey.create(Registries.DIMENSION_TYPE,start.dimensionType()));
        level=new ClientLevel(connection,new ClientLevel.ClientLevelData(Difficulty.NORMAL,false,false),
                ResourceKey.create(Registries.DIMENSION,start.connection().target().dimension()),type,2,0,mc::getProfiler,mc.levelRenderer,false,0) {
            @Override public void onChunkLoaded(ChunkPos pos) {}
            @Override public void setBlocksDirty(BlockPos p,BlockState a,BlockState b) {}
            @Override public void setSectionDirtyWithNeighbors(int x,int y,int z) {}
            @Override public void sendBlockUpdated(BlockPos p,BlockState a,BlockState b,int flags) {}
        };
        var pos=BlockPos.containing(start.connection().target().center());
        level.getChunkSource().updateViewCenter(pos.getX()>>4,pos.getZ()>>4);
        baseY=(pos.getY()-24)&~15;
        lightmap=new DynamicTexture(16,16,false);
        try {level.setDayTime(start.dayTime());updateLightmap();}
        catch(RuntimeException|Error failure) {lightmap.close();throw failure;}
    }
    void accept(PortalNetwork.Chunk message) {
        int hash=Arrays.hashCode(message.compressed());
        var packet=message.unpack();var pos=new ChunkPos(packet.getX(),packet.getZ());
        var center=new ChunkPos(BlockPos.containing(start.connection().target().center()));
        if(Math.abs(pos.x-center.x)>1||Math.abs(pos.z-center.z)>1)return;
        lastPacket=System.nanoTime();
        if(Objects.equals(hashes.put(pos,hash),hash))return;
        var data=packet.getChunkData();
        var b=data.getReadBuffer();
        try {level.getChunkSource().replaceWithPacketData(pos.x,pos.z,b,data.getHeightmaps(),data.getBlockEntitiesTagsConsumer(pos.x,pos.z));}
        finally {b.release();}
        var lights=packet.getLightData();
        light(pos,LightLayer.SKY,lights.getSkyYMask(),lights.getEmptySkyYMask(),lights.getSkyUpdates());
        light(pos,LightLayer.BLOCK,lights.getBlockYMask(),lights.getEmptyBlockYMask(),lights.getBlockUpdates());
        level.getLightEngine().setLightEnabled(pos,true);
        level.getLightEngine().runLightUpdates();
        dirty.add(pos);
        for(var direction:Direction.Plane.HORIZONTAL) {
            var neighbor=new ChunkPos(pos.x+direction.getStepX(),pos.z+direction.getStepZ());
            if(hashes.containsKey(neighbor))dirty.add(neighbor);
        }
    }
    private void light(ChunkPos pos,LightLayer layer,BitSet mask,BitSet empty,List<byte[]> bytes) {
        var engine=level.getLightEngine();var iterator=bytes.iterator();
        for(int i=0;i<engine.getLightSectionCount();i++) {
            var section=SectionPos.of(pos,engine.getMinLightSection()+i);
            if(mask.get(i))engine.queueSectionData(layer,section,new DataLayer(iterator.next().clone()));
            else if(empty.get(i))engine.queueSectionData(layer,section,new DataLayer());
        }
    }
    void rebuild() {
        if(dirty.isEmpty())return;
        var pos=dirty.iterator().next();dirty.remove(pos);
        var mesh=new PortalMesh(level,pos,baseY);var previous=meshes.put(pos,mesh);if(previous!=null)previous.close();
    }
    void accept(PortalNetwork.Actors packet) {
        var b=new FriendlyByteBuf(Unpooled.wrappedBuffer(packet.data()));
        Set<Integer> seen=new HashSet<>();
        try {
            int count=b.readVarInt();if(count<0||count>48)throw new IllegalArgumentException("Actor budget");
            for(int i=0;i<count;i++) {
                var spawn=new ClientboundAddEntityPacket(b);String name=b.readUtf(64);
                var data=new ClientboundSetEntityDataPacket(b);
                var entity=actors.get(spawn.getId());
                if(entity==null||entity.getType()!=spawn.getType()||!entity.getUUID().equals(spawn.getUUID())) {
                    entity=spawn.getType()==EntityType.PLAYER?new RemotePlayer(level,new GameProfile(spawn.getUUID(),name)):spawn.getType().create(level);
                    if(entity!=null) {entity.recreateFromPacket(spawn);entity.setOldPosAndRot();actors.put(spawn.getId(),entity);}
                }
                if(entity!=null) {
                    seen.add(spawn.getId());positions.put(spawn.getId(),new Vec3(spawn.getX(),spawn.getY(),spawn.getZ()));
                    entity.setYRot(spawn.getYRot());entity.setXRot(spawn.getXRot());
                    entity.getEntityData().assignValues(data.packedItems());
                    if(entity instanceof LivingEntity living) {living.yBodyRot=spawn.getYRot();living.yHeadRot=spawn.getYHeadRot();}
                }
                for(var slot:EquipmentSlot.values()) {
                    var item=b.readItem();if(entity instanceof LivingEntity living)living.setItemSlot(slot,item);
                }
            }
        } finally {b.release();}
        actors.keySet().retainAll(seen);positions.keySet().retainAll(seen);
        level.setDayTime(packet.dayTime());updateLightmap();lastPacket=System.nanoTime();
    }
    void tickActors() {
        for(var entry:actors.entrySet()) {
            var entity=entry.getValue();var target=positions.get(entry.getKey());if(target==null)continue;
            var old=entity.position();entity.setOldPosAndRot();entity.setPos(old.lerp(target,.5));entity.tickCount++;
            if(entity instanceof LivingEntity living) {
                living.yBodyRotO=living.yBodyRot;living.yHeadRotO=living.yHeadRot;
                living.walkAnimation.update((float)Math.min(1,entity.position().subtract(old).horizontalDistance()*4),.4F);
            }
        }
    }
    private void updateLightmap() {
        NativeImage image=Objects.requireNonNull(lightmap.getPixels());
        float sky=level.dimensionType().hasSkyLight()?level.getSkyDarken(1):0;
        float ambient=level.dimensionType().ambientLight();
        for(int s=0;s<16;s++)for(int block=0;block<16;block++) {
            float a=Math.max(ambient,Math.max(s/15F*(.15F+.85F*sky),block/15F));
            if(level.effects().constantAmbientLight())a=Math.max(.22F,a);
            float gamma=Minecraft.getInstance().options.gamma().get().floatValue();
            a=net.minecraft.util.Mth.lerp(gamma,a,1-(float)Math.pow(1-a,4));
            int c=Math.min(255,(int)(255*(.04F+.96F*a)));
            image.setPixelRGBA(block,s,0xff000000|c<<16|c<<8|c);
        }
        lightmap.upload();
    }
    @Override public void close() {meshes.values().forEach(PortalMesh::close);meshes.clear();actors.clear();dirty.clear();lightmap.close();}
}
