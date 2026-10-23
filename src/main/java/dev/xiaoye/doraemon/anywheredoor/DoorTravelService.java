package dev.xiaoye.doraemon.anywheredoor;

import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.registry.GadgetRegistry;
import net.minecraft.core.*;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.*;

@Mod.EventBusSubscriber(modid=DoraemonGadgets.MOD_ID)
public final class DoorTravelService {
    private record Trip(ServerPlayer player,ServerLevel level,ServerLevel destination,BlockPos source,UUID doorId,UUID pairId,UUID waypointId,
                        BlockPos target,int started,DoorChunks chunks,boolean travel,boolean walking,boolean back) {}
    private static final Map<UUID,Trip> TRIPS=new HashMap<>();
    private record Arrival(net.minecraft.resources.ResourceLocation dimension,BlockPos pos) {}
    private static final Map<UUID,Arrival> ARRIVALS=new HashMap<>();
    public static void use(ServerPlayer p,AnywhereDoorBlockEntity d) {
        begin(p,d,true,false);
    }
    public static void prepare(ServerPlayer p,AnywhereDoorBlockEntity d) {begin(p,d,false,false);}
    public static void walk(ServerPlayer p,AnywhereDoorBlockEntity d) {
        if(d.pairId==null)return;
        var arrival=ARRIVALS.get(p.getUUID());
        if(arrival!=null) {
            if(p.level().dimension().location().equals(arrival.dimension)&&p.position().distanceToSqr(Vec3.atBottomCenterOf(arrival.pos))<2.25)return;
            ARRIVALS.remove(p.getUUID());
        }
        var facing=d.getBlockState().getValue(AnywhereDoorBlock.FACING);
        var surface=dev.xiaoye.doraemon.portal.PortalLinks.door(p.level(),d.getBlockPos(),facing);
        double distance=surface.distance(p.position());
        double before=surface.distance(new Vec3(p.xo,p.yo,p.zo));
        if(Math.abs(distance)>.27||Math.abs(before-distance)<.001)return;
        if(before*distance>0&&Math.abs(distance)>=Math.abs(before))return;
        begin(p,d,true,true);
    }
    @SubscribeEvent public static void releaseArrival(TickEvent.PlayerTickEvent event) {
        if(event.phase!=TickEvent.Phase.END||!(event.player instanceof ServerPlayer p))return;
        var arrival=ARRIVALS.get(p.getUUID());
        if(arrival!=null&&(!p.level().dimension().location().equals(arrival.dimension)
                ||p.position().distanceToSqr(Vec3.atBottomCenterOf(arrival.pos))>=2.25))ARRIVALS.remove(p.getUUID());
    }
    private static void begin(ServerPlayer p,AnywhereDoorBlockEntity d,boolean travel,boolean walking) {
        if(!DoorConfigService.near(p,d)||TRIPS.containsKey(p.getUUID())) return;
        if(p.isPassenger()||p.isVehicle()||p.isSleeping()) {DoorConfigService.tell(p,"请先下坐骑、离开睡眠状态再使用任意门。");return;}
        ServerLevel l=p.serverLevel();ServerLevel destination;BlockPos target;
        if(d.pairId!=null) {
            var ledger=DoorLinkData.get(p.server);var link=ledger.find(d.pairId);
            if(ledger.isRetired(d.pairId)) {DoorPairService.erase(d);DoorConfigService.tell(p,"连接已结束，这扇任意门已同步清理。");return;}
            var other=link==null?null:link.other(d);
            if(other==null) {DoorPairService.broken(d);DoorConfigService.tell(p,"连接已失效，请重新配置任意门。");return;}
            destination=p.server.getLevel(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION,other.dimension()));
            target=other.pos();
        } else {
            if(!p.getUUID().equals(d.owner)) {DoorConfigService.tell(p,"未连接的任意门只能由放置者使用自己的路径点。");return;}
            if(d.binding==null) {DoorConfigService.tell(p,"当前任意门尚未绑定路径点");return;}
            Waypoint w=WaypointData.get(p.server).find(p.getUUID(),d.binding);
            if(w==null) {DoorConfigService.tell(p,"当前绑定的路径点已不存在，请重新配置任意门。");return;}
            destination=p.server.getLevel(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION,w.dimension()));
            target=w.pos();
        }
        if(destination==null) {DoorConfigService.tell(p,"目标维度未加载或对应模组已移除；绑定已保留。");return;}
        if(target.getY()<destination.getMinBuildHeight()||target.getY()>=destination.getMaxBuildHeight()||!destination.getWorldBorder().isWithinBounds(target)) {
            DoorConfigService.tell(p,"目标位置不在世界有效范围内。");return;
        }
        DoorChunks chunks=new DoorChunks(destination,target,DoorSafety.RADIUS+2);
        var surface=dev.xiaoye.doraemon.portal.PortalLinks.door(l,d.getBlockPos(),d.getBlockState().getValue(AnywhereDoorBlock.FACING));
        TRIPS.put(p.getUUID(),new Trip(p,l,destination,d.getBlockPos(),d.doorId,d.pairId,d.binding,target,p.server.getTickCount(),chunks,travel,walking,surface.distance(p.position())<0));
        DoorConfigService.tell(p,"正在检查目的地…");
    }
    @SubscribeEvent public static void tick(TickEvent.ServerTickEvent e) {
        if(e.phase!=TickEvent.Phase.END) return;
        for(Trip t:new ArrayList<>(TRIPS.values())) {
            ServerPlayer p=t.player;
            var source=t.level.hasChunkAt(t.source)?AnywhereDoorBlock.at(t.level,t.source):null;
            if(p.hasDisconnected()||source==null||!source.doorId.equals(t.doorId)||!DoorConfigService.near(p,source)
                    ||!Objects.equals(source.pairId,t.pairId)||!Objects.equals(source.binding,t.waypointId)||p.isPassenger()||p.isVehicle()||p.isSleeping()) {
                finish(t);if(!p.hasDisconnected()) DoorConfigService.tell(p,"传送已取消：玩家或起点任意门状态发生变化。");continue;
            }
            if(p.server.getTickCount()-t.started>200) {finish(t);DoorConfigService.tell(p,"目的地区块加载超时，请稍后重试。");continue;}
            if(!t.chunks.ready()) continue;
            try { perform(t,source); } finally { finish(t); }
        }
    }
    private static void finish(Trip t) { TRIPS.remove(t.player.getUUID());t.chunks.close(); }
    private static void perform(Trip t,AnywhereDoorBlockEntity source) {
        ServerPlayer p=t.player;ServerLevel l=t.destination;AnywhereDoorBlockEntity peer;Vec3 exit;boolean generated=false;
        // Respect the loader's travel cancellation before creating a remote endpoint or pair.
        if(l!=t.level && !net.minecraftforge.common.ForgeHooks.onTravelToDimension(p,l.dimension())) {
            DoorConfigService.tell(p,"目标维度禁止此次传送。");return;
        }
        if(!dev.xiaoye.doraemon.compat.CompatRules.mayAccess(p,l,t.target,
                dev.xiaoye.doraemon.compat.CompatAccessEvent.Action.TELEPORT)) {
            DoorConfigService.tell(p,"目标区域拒绝空间连接或传送，路径点绑定已保留。");return;
        }
        if(t.pairId!=null) {
            peer=AnywhereDoorBlock.at(l,t.target);
            if(!DoorPairService.matches(source,peer)) {DoorPairService.broken(source);DoorConfigService.tell(p,"另一端任意门已失效，请重新配置。");return;}
            exit=DoorSafety.exit(l,peer.getBlockPos(),peer.getBlockState().getValue(AnywhereDoorBlock.FACING),p);
            if(exit==null) {DoorConfigService.tell(p,"另一端任意门出口已被占用，传送已取消。");return;}
        } else {
            // Re-read after asynchronous chunk loading: deletion, replacement or dimension changes win.
            Waypoint w=WaypointData.get(p.server).find(p.getUUID(),source.binding);
            if(w==null||!Objects.equals(source.binding,t.waypointId)) {DoorConfigService.tell(p,"当前绑定的路径点已不存在，请重新配置任意门。");return;}
            if(!w.dimension().equals(l.dimension().location())||!w.pos().equals(t.target)) {DoorConfigService.tell(p,"目标路径点已改变。");return;}
            DoorSafety.Destination destination=DoorSafety.find(l,w,p);
            if(destination==null) {DoorConfigService.tell(p,"目标附近没有足够空间放置任意门。");return;}
            if(!l.mayInteract(p,destination.door())||!l.mayInteract(p,destination.door().above())) {DoorConfigService.tell(p,"目标位置不允许放置任意门。");return;}
            peer=generate(l,destination,p);
            if(peer==null) {DoorConfigService.tell(p,"目标位置无法放置任意门，传送已取消。");return;}
            // Forge placement callbacks may change either endpoint. Validate again before committing a link.
            if(!DoorConfigService.near(p,source)||source.pairId!=null||!AnywhereDoorBlock.complete(l,peer.getBlockPos())) {DoorPairService.erase(peer);return;}
            exit=DoorSafety.exit(l,peer.getBlockPos(),destination.facing(),p);
            if(exit==null) {DoorPairService.erase(peer);DoorConfigService.tell(p,"目的地出口被占用，传送已取消。");return;}
            generated=true;
        }
        // Both endpoints are now committed on this single server tick, before moving the player.
        Direction facing=peer.getBlockState().getValue(AnywhereDoorBlock.FACING);
        if(!dev.xiaoye.doraemon.compat.CompatRules.mayAccess(p,l,BlockPos.containing(exit),
                dev.xiaoye.doraemon.compat.CompatAccessEvent.Action.TELEPORT)) {
            if(generated) DoorPairService.erase(peer);return;
        }
        if(generated) {DoorPairService.connect(source,peer);peer.suppressDrop=false;}
        if(!t.travel) {DoorConfigService.tell(p,"空间连接已打开，可走入任意门。");return;}
        float yaw=(float)(Math.toDegrees(Math.atan2(-(exit.x-peer.getBlockPos().getX()-.5),exit.z-peer.getBlockPos().getZ()-.5)));
        if(!Float.isFinite(yaw)) yaw=facing.toYRot();
        float pitch=0;
        if(t.walking) {
            Direction from=source.getBlockState().getValue(AnywhereDoorBlock.FACING);
            Direction to=facing;
            if(t.back) {from=from.getOpposite();to=to.getOpposite();}
            var link=new dev.xiaoye.doraemon.portal.PortalConnection(source.pairId,false,
                    dev.xiaoye.doraemon.portal.PortalLinks.door(t.level,t.source,from),
                    dev.xiaoye.doraemon.portal.PortalLinks.door(l,peer.getBlockPos(),to));
            Vec3 look=link.vector(p.getLookAngle());
            yaw=(float)Math.toDegrees(Math.atan2(-look.x,look.z));pitch=(float)-Math.toDegrees(Math.asin(net.minecraft.util.Mth.clamp(look.y,-1,1)));
            // Prefer the actual destination face, retaining the legacy safe-exit search if it is obstructed.
            Vec3 preferred=Vec3.atBottomCenterOf(peer.getBlockPos().relative(to));
            if(dev.xiaoye.doraemon.throughring.TunnelSafety.clear(l,p,dev.xiaoye.doraemon.gravitypaint.GravityPlayerGeometry.box(p,preferred,
                    p.level()==l?dev.xiaoye.doraemon.gravitypaint.GravityManager.gravityOf(p):Direction.DOWN))
                    &&DoorSafety.supported(l,BlockPos.containing(preferred))
                    &&dev.xiaoye.doraemon.compat.CompatRules.mayAccess(p,l,BlockPos.containing(preferred),
                            dev.xiaoye.doraemon.compat.CompatAccessEvent.Action.TELEPORT))exit=preferred;
        }
        ARRIVALS.put(p.getUUID(),new Arrival(l.dimension().location(),peer.getBlockPos()));
        p.stopFallFlying();p.setDeltaMovement(Vec3.ZERO);p.fallDistance=0;
        p.teleportTo(l,exit.x,exit.y,exit.z,yaw,pitch);p.setDeltaMovement(Vec3.ZERO);p.fallDistance=0;
        dev.xiaoye.doraemon.gravitypaint.GravityManager.afterTravel(p, true);
        dev.xiaoye.doraemon.takecopter.FlightController.afterTunnelTravel(p, Vec3.ZERO);
        l.playSound(null,peer.getBlockPos(),SoundEvents.ENDERMAN_TELEPORT,SoundSource.PLAYERS,.6F,1.2F);
    }
    private static AnywhereDoorBlockEntity generate(ServerLevel l,DoorSafety.Destination target,ServerPlayer p) {
        BlockPos pos=target.door();
        if(!DoorSafety.doorSpace(l,pos)) return null;
        var lower=GadgetRegistry.ANYWHERE_DOOR_BLOCK.get().defaultBlockState().setValue(AnywhereDoorBlock.FACING,target.facing());
        var beforeLow=BlockSnapshot.create(l.dimension(),l,pos);var beforeHigh=BlockSnapshot.create(l.dimension(),l,pos.above());
        if(!l.setBlock(pos,lower,3)) return null;
        var d=AnywhereDoorBlock.at(l,pos);
        if(d==null) {l.removeBlock(pos,false);return null;}
        d.suppressDrop=true;d.placed(p.getUUID(),GadgetRegistry.ANYWHERE_DOOR.get().getDefaultInstance());
        if(!l.setBlock(pos.above(),lower.setValue(AnywhereDoorBlock.HALF,DoubleBlockHalf.UPPER),3)
                ||ForgeEventFactory.onBlockPlace(p,beforeLow,Direction.UP)||ForgeEventFactory.onBlockPlace(p,beforeHigh,Direction.UP)) {
            DoorPairService.erase(d);return null;
        }
        return d;
    }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent e) {Trip t=TRIPS.get(e.getEntity().getUUID());if(t!=null) finish(t);ARRIVALS.remove(e.getEntity().getUUID());}
    @SubscribeEvent public static void stopped(ServerStoppedEvent e) {TRIPS.values().forEach(t->t.chunks.close());TRIPS.clear();ARRIVALS.clear();}
    private DoorTravelService() {}
}
