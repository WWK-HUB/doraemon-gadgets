package dev.xiaoye.doraemon.portal;

import com.mojang.logging.LogUtils;
import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.anywheredoor.DoorChunks;
import dev.xiaoye.doraemon.compat.*;
import dev.xiaoye.doraemon.mixin.PortalEntityDataAccessor;
import dev.xiaoye.doraemon.network.PortalNetwork;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.*;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.*;

/** One observer stream per player, at most eight globally. Tickets live only as long as the observer lease. */
@Mod.EventBusSubscriber(modid=DoraemonGadgets.MOD_ID)
public final class PortalViewService {
    private static final Map<UUID,View> VIEWS=new HashMap<>();
    private static final Map<UUID,Integer> LAST_QUERY=new HashMap<>();
    private static final class View implements AutoCloseable {
        final ServerPlayer player; final PortalNetwork.Query query; final PortalLinks.Target target; final DoorChunks tickets;
        final List<ChunkPos> chunks=new ArrayList<>();
        PortalConnection connection; int lease,index,windowBytes,windowTick; final int started;
        View(ServerPlayer p,PortalNetwork.Query q,PortalLinks.Target target) {
            player=p;query=q;this.target=target;lease=started=p.server.getTickCount();
            tickets=new DoorChunks(target.level(),target.pos(),16);
            var center=new ChunkPos(target.pos());
            for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++)chunks.add(new ChunkPos(center.x+x,center.z+z));
            chunks.sort(Comparator.comparingInt(c->Math.abs(c.x-center.x)+Math.abs(c.z-center.z)));
        }
        @Override public void close() {tickets.close();if(!player.hasDisconnected())PortalNetwork.send(player,new PortalNetwork.End(query.session()));}
    }
    public static void query(ServerPlayer p,PortalNetwork.Query query) {
        int now=p.server.getTickCount();
        var existing=VIEWS.get(p.getUUID());
        if(query.close()) {if(existing!=null&&existing.query.session().equals(query.session()))close(p.getUUID());return;}
        if(now-LAST_QUERY.getOrDefault(p.getUUID(),-100)<5)return;
        LAST_QUERY.put(p.getUUID(),now);
        if(existing!=null&&existing.query.equals(query)) {existing.lease=now;return;}
        close(p.getUUID());
        var target=PortalLinks.target(p,query);
        if(target==null||VIEWS.size()>=8) {PortalNetwork.send(p,new PortalNetwork.End(query.session()));return;}
        VIEWS.put(p.getUUID(),new View(p,query,target));
    }
    @SubscribeEvent public static void tick(TickEvent.ServerTickEvent event) {
        if(event.phase!=TickEvent.Phase.END)return;
        int now=event.getServer().getTickCount();
        for(var view:new ArrayList<>(VIEWS.values())) {
            try {
                if(now-view.windowTick>=20) {view.windowTick=now;view.windowBytes=0;}
                if(view.player.hasDisconnected()||now-view.lease>40||PortalLinks.target(view.player,view.query)==null) {close(view.player.getUUID());continue;}
                if(now%40==0)view.tickets.refresh();
                if(!view.tickets.ready()) {if(now-view.started>200)close(view.player.getUUID());continue;}
                var link=PortalLinks.resolve(view.player,view.query);
                if(link==null) {close(view.player.getUUID());continue;}
                if(view.connection==null) {
                    view.connection=link;
                    var type=view.target.level().dimensionTypeRegistration().unwrapKey().orElseThrow().location();
                    PortalNetwork.send(view.player,new PortalNetwork.Start(view.query.session(),link,type,view.target.level().getDayTime()));
                } else if(!view.connection.equals(link)) {close(view.player.getUUID());continue;}
                if(now%4==0) {sendChunk(view);sendActors(view);}
            } catch(RuntimeException exception) {
                LogUtils.getLogger().warn("Closing failed portal stream for {}",view.player.getUUID(),exception);close(view.player.getUUID());
            }
        }
    }
    private static boolean mayView(View view,ChunkPos pos) {
        var level=view.target.level();
        var area=new AABB(pos.getMinBlockX(),level.getMinBuildHeight(),pos.getMinBlockZ(),pos.getMaxBlockX()+1,level.getMaxBuildHeight(),pos.getMaxBlockZ()+1);
        // Whole-region permission hook: protection integrations can reject any overlap, rather than only the center.
        if(MinecraftForge.EVENT_BUS.post(new CompatAccessEvent(view.player,level,view.target.pos(),area)))return false;
        for(int x=pos.getMinBlockX();x<=pos.getMaxBlockX();x++)for(int z=pos.getMinBlockZ();z<=pos.getMaxBlockZ();z++)
            if(!level.mayInteract(view.player,new BlockPos(x,view.target.pos().getY(),z)))return false;
        return true;
    }
    private static void sendChunk(View view) {
        var pos=view.chunks.get(view.index++%view.chunks.size());
        if(!mayView(view,pos)) {close(view.player.getUUID());return;}
        var level=view.target.level();var chunk=level.getChunkSource().getChunkNow(pos.x,pos.z);if(chunk==null)return;
        var b=new FriendlyByteBuf(Unpooled.buffer());
        try {
            new ClientboundLevelChunkWithLightPacket(chunk,level.getLightEngine(),null,null).write(b);
            if(b.readableBytes()>PortalNetwork.MAX_RAW)throw new IllegalStateException("Remote chunk exceeds budget");
            var bytes=new byte[b.readableBytes()];b.readBytes(bytes);var compressed=PortalNetwork.compress(bytes);
            if(compressed.length>PortalNetwork.MAX_COMPRESSED)throw new IllegalStateException("Compressed chunk exceeds budget");
            if(view.windowBytes+compressed.length>512*1024)return;
            view.windowBytes+=compressed.length;
            PortalNetwork.send(view.player,new PortalNetwork.Chunk(view.query.session(),compressed));
        } finally {b.release();}
    }
    private static void sendActors(View view) {
        if(!VIEWS.containsValue(view))return;
        var level=view.target.level();var center=view.connection.target().center();
        var entities=level.getEntities((Entity)null,new AABB(center,center).inflate(23,30,23),e->
                !e.isSpectator()&&!e.isInvisibleTo(view.player)&&!(e instanceof dev.xiaoye.doraemon.throughring.RingEndpoint))
                .stream().filter(e->CompatRules.mayAccess(view.player,level,e.blockPosition(),CompatAccessEvent.Action.PORTAL_VIEW))
                .sorted(Comparator.comparingDouble(e->e.position().distanceToSqr(center))).limit(48).toList();
        var b=new FriendlyByteBuf(Unpooled.buffer());
        try {
            b.writeVarInt(entities.size());
            for(var entity:entities) {
                new ClientboundAddEntityPacket(entity).write(b);
                b.writeUtf(entity instanceof ServerPlayer player?player.getGameProfile().getName():"",64);
                List<net.minecraft.network.syncher.SynchedEntityData.DataValue<?>> data=new ArrayList<>();
                for(var item:((PortalEntityDataAccessor)entity.getEntityData()).doraemon$portalItems().values())data.add(item.value());
                new ClientboundSetEntityDataPacket(entity.getId(),data).write(b);
                for(var slot:EquipmentSlot.values())b.writeItem(entity instanceof LivingEntity living?living.getItemBySlot(slot):net.minecraft.world.item.ItemStack.EMPTY);
            }
            if(b.readableBytes()>PortalNetwork.MAX_COMPRESSED)return;
            if(view.windowBytes+b.readableBytes()>512*1024)return;
            view.windowBytes+=b.readableBytes();
            var bytes=new byte[b.readableBytes()];b.readBytes(bytes);
            PortalNetwork.send(view.player,new PortalNetwork.Actors(view.query.session(),level.getDayTime(),bytes));
        } finally {b.release();}
    }
    private static void close(UUID player) {var view=VIEWS.remove(player);if(view!=null)view.close();}
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent e) {close(e.getEntity().getUUID());LAST_QUERY.remove(e.getEntity().getUUID());}
    @SubscribeEvent public static void dimension(PlayerEvent.PlayerChangedDimensionEvent e) {close(e.getEntity().getUUID());LAST_QUERY.remove(e.getEntity().getUUID());}
    @SubscribeEvent public static void stopped(ServerStoppedEvent e) {VIEWS.values().forEach(View::close);VIEWS.clear();LAST_QUERY.clear();}
    private PortalViewService() {}
}
