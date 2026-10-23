package dev.xiaoye.doraemon.client.portal;

import com.mojang.logging.LogUtils;
import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.anywheredoor.AnywhereDoorBlock;
import dev.xiaoye.doraemon.network.PortalNetwork;
import dev.xiaoye.doraemon.portal.*;
import dev.xiaoye.doraemon.throughring.RingEndpoint;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.*;
import net.minecraft.world.level.ChunkPos;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.*;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.*;

@Mod.EventBusSubscriber(modid=DoraemonGadgets.MOD_ID,value=Dist.CLIENT)
public final class PortalClient {
    record Candidate(PortalSurface surface,boolean ring,int entity,BlockPos door) {
        PortalNetwork.Query query(UUID session,boolean close) {return new PortalNetwork.Query(session,ring,entity,door,close);}
    }
    static PortalScene scene;
    static Candidate selected;
    private static UUID session;
    private static net.minecraft.client.multiplayer.ClientLevel owner;
    private static int tick;
    private static boolean failed;
    private static boolean warned;
    static List<Candidate> candidates=new ArrayList<>();
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        if(event.phase!=TickEvent.Phase.END)return;
        var mc=Minecraft.getInstance();
        if(owner!=mc.level) {reset(false);owner=mc.level;failed=false;warned=false;}
        if(mc.level==null||mc.player==null||mc.getConnection()==null)return;
        if(scene!=null)scene.tickActors();
        if(++tick%10!=0)return;
        candidates=discover();
        if(failed)return;
        if(selected!=null&&candidates.stream().noneMatch(c->same(c,selected)))reset(true);
        if(selected!=null)PortalNetwork.query(selected.query(session,false));
    }
    static void select(Candidate candidate) {
        if(net.minecraftforge.fml.ModList.get().isLoaded("oculus")||net.minecraftforge.fml.ModList.get().isLoaded("iris")||Minecraft.useShaderTransparency()) {
            if(!warned&&Minecraft.getInstance().player!=null) {
                warned=true;Minecraft.getInstance().player.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.doraemon_gadgets.portal.compatibility"),false);
            }
            return;
        }
        if(failed||selected!=null&&same(selected,candidate))return;
        reset(true);selected=candidate;session=UUID.randomUUID();PortalNetwork.query(candidate.query(session,false));
    }
    private static boolean same(Candidate a,Candidate b) {return a.ring==b.ring&&a.entity==b.entity&&a.door.equals(b.door);}
    private static List<Candidate> discover() {
        var mc=Minecraft.getInstance();var level=mc.level;var result=new ArrayList<Candidate>();
        var eye=mc.gameRenderer.getMainCamera().getPosition();
        for(var e:level.getEntitiesOfClass(RingEndpoint.class,new AABB(eye,eye).inflate(24)))
            if(e.tunnelId()!=null)result.add(new Candidate(PortalLinks.ring(level,e.end()),true,e.getId(),BlockPos.ZERO));
        var center=new ChunkPos(BlockPos.containing(eye));
        for(int x=center.x-2;x<=center.x+2;x++)for(int z=center.z-2;z<=center.z+2;z++) {
            var chunk=level.getChunkSource().getChunk(x,z,net.minecraft.world.level.chunk.ChunkStatus.FULL,false);if(chunk==null)continue;
            for(var be:chunk.getBlockEntities().values()) {
                var state=be.getBlockState();
                if(!(state.getBlock() instanceof AnywhereDoorBlock)||!state.getValue(AnywhereDoorBlock.OPEN))continue;
                var surface=PortalLinks.door(level,be.getBlockPos(),state.getValue(AnywhereDoorBlock.FACING));
                if(surface.center().distanceToSqr(eye)>24*24)continue;
                if(surface.distance(eye)<0)surface=PortalLinks.door(level,be.getBlockPos(),surface.facing().getOpposite());
                result.add(new Candidate(surface,false,0,be.getBlockPos()));
            }
        }
        return result;
    }
    public static void start(PortalNetwork.Start packet) {
        if(failed||!packet.session().equals(session)||Minecraft.getInstance().level!=owner)return;
        try {if(scene!=null)scene.close();scene=new PortalScene(packet);}catch(RuntimeException e){fail(e);}
    }
    public static void chunk(PortalNetwork.Chunk packet) {
        if(scene==null||!packet.session().equals(session))return;
        try {scene.accept(packet);}catch(RuntimeException e){fail(e);}
    }
    public static void actors(PortalNetwork.Actors packet) {
        if(scene==null||!packet.session().equals(session))return;
        try {scene.accept(packet);}catch(RuntimeException e){fail(e);}
    }
    public static void end(UUID id) {if(id.equals(session))reset(false);}
    static void fail(RuntimeException e) {
        LogUtils.getLogger().warn("Portal view unavailable; traditional travel remains active",e);
        PortalRenderer.discardEntityBuffers();
        failed=true;reset(true);
    }
    static void reset(boolean notify) {
        if(notify&&selected!=null&&session!=null&&Minecraft.getInstance().getConnection()!=null)PortalNetwork.query(selected.query(session,true));
        if(scene!=null)scene.close();scene=null;selected=null;session=null;PortalRenderer.close();
    }
    static void reload() {reset(true);failed=false;warned=false;}
    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {reset(false);candidates.clear();PortalRenderer.close();owner=null;}
    private PortalClient() {}
}
