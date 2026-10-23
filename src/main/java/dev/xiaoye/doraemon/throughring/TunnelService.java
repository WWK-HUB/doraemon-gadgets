package dev.xiaoye.doraemon.throughring;

import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.registry.GadgetRegistry;
import dev.xiaoye.doraemon.takecopter.FlightController;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.*;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.*;

@Mod.EventBusSubscriber(modid=DoraemonGadgets.MOD_ID)
public final class TunnelService {
    private static final Map<UUID,Long> COOLDOWN=new HashMap<>(), MESSAGES=new HashMap<>();
    private record ExitLock(UUID tunnel,TunnelEnd end) {}
    private static final Map<UUID,ExitLock> EXIT_LOCKS=new HashMap<>();
    public static void tell(Player p,String key) {p.displayClientMessage(Component.translatable("message.doraemon_gadgets.ring."+key),true);}
    public static TunnelData.Tunnel place(ServerPlayer p,TunnelEnd a,ItemStack stack) {
        var l=p.serverLevel();
        if(!TunnelSafety.modelClear(l,a)) {tell(p,"blocked");return null;}
        var search=TunnelSafety.search(l,a,RingSettings.depth(stack));
        if(search.error()!=null) {tell(p,search.error());return null;}
        if(TunnelSafety.path(l,a,search.length(),p)!=null) {tell(p,"blocked");return null;}
        if(!l.mayInteract(p,BlockPos.containing(search.exit().center())))return null;
        for(var t:TunnelData.get(l).all())for(var end:List.of(t.a(),t.b()))
            if(end.bounds().inflate(.15).intersects(a.bounds())||end.bounds().inflate(.15).intersects(search.exit().bounds())) {tell(p,"overlap");return null;}
        var item=stack.copy();item.setCount(1);RingSettings.setDepth(item,RingSettings.depth(item));
        var t=new TunnelData.Tunnel(UUID.randomUUID(),p.getUUID(),a,search.exit(),search.length(),item);
        var first=new RingEndpoint(GadgetRegistry.RING_ENDPOINT.get(),l);first.configure(t,false);
        var second=new RingEndpoint(GadgetRegistry.RING_ENDPOINT.get(),l);second.configure(t,true);
        TunnelData.get(l).add(t);
        if(!l.addFreshEntity(first)||!l.addFreshEntity(second)) {
            TunnelData.get(l).retire(t.id());first.discard();second.discard();tell(p,"blocked");return null;
        }
        return t;
    }
    public static void dismantle(ServerLevel l,UUID id,TunnelEnd side,Player player) {
        if(id==null)return;
        // Retire BEFORE discarding either endpoint or emitting loot: stale entities and repeated attacks cannot refund.
        var t=TunnelData.get(l).retire(id);if(t==null)return;
        for(boolean second:new boolean[]{false,true}) {var e=l.getEntity(t.entityId(second));if(e!=null)e.discard();}
        Vec3 drop=side.center().add(side.n().scale(.45));
        if(player!=null) {
            // Keep the drop on the selected end, even when a wall has since covered its plane.
            AABB itemBox=new AABB(drop.x-.125,drop.y,drop.z-.125,drop.x+.125,drop.y+.25,drop.z+.125);
            if(!TunnelSafety.clear(l,null,itemBox))drop=player.position().add(0,.2,0);
        }
        var entity=new ItemEntity(l,drop.x,drop.y,drop.z,t.item().copy());entity.setDefaultPickUpDelay();entity.setDeltaMovement(side.n().scale(.06));l.addFreshEntity(entity);
    }
    public static void reconcile(ServerLevel l,TunnelData.Tunnel t) {
        if(!l.hasChunkAt(BlockPos.containing(t.a().center()))||!l.hasChunkAt(BlockPos.containing(t.b().center())))return;
        if(TunnelSafety.modelClear(l,t.a())||TunnelSafety.modelClear(l,t.b()))return;
        // Both visual surfaces covered: only retire once a real free refund location exists.
        for(var side:List.of(t.a(),t.b()))for(int step=1;step<=4;step++) {
            Vec3 p=side.center().add(side.n().scale(step));
            if(TunnelSafety.clear(l,null,new AABB(p.x-.2,p.y-.2,p.z-.2,p.x+.2,p.y+.2,p.z+.2))) {
                dismantle(l,t.id(),new TunnelEnd(p.subtract(side.n().scale(.45)),side.normal()),null);return;
            }
        }
    }
    public static boolean travel(ServerPlayer p,int endpointId,Vec3 movement) {
        var l=p.serverLevel();long now=l.getGameTime();
        if(!p.isAlive()||p.isSpectator()||p.isPassenger()||p.isVehicle()||p.isSleeping()||COOLDOWN.getOrDefault(p.getUUID(),0L)>now)return false;
        if(!(l.getEntity(endpointId) instanceof RingEndpoint ring)||ring.tunnelId()==null)return false;
        var t=TunnelData.get(l).find(ring.tunnelId());
        if(t==null||t.length()<1||t.length()>TunnelTuning.MAX_PENETRATION_DEPTH||!ring.getUUID().equals(t.entityId(ring.second())))return false;
        releaseExit(p);
        var exitLock=EXIT_LOCKS.get(p.getUUID());
        if(exitLock!=null&&exitLock.tunnel.equals(t.id()))return false;
        var a=t.end(ring.second());var b=t.end(!ring.second());
        Double fraction=TunnelMovement.contactFraction(a,p.getBoundingBox(),movement);
        if(fraction==null)return false;
        // The request only describes an intersection. It never selects a destination or sets velocity.
        if(!TunnelMovement.approachClear(l,p,p.getBoundingBox(),movement.scale(fraction)))return false;
        for(int depth=0;depth<=t.length();depth++)TunnelSafety.loadAround(l,t.a().center().subtract(t.a().n().scale(depth)));
        String pathError=TunnelSafety.path(l,t.a(),t.length(),p);
        Vec3 target=TunnelSafety.safeExit(l,p,b,p.getBoundingBox());
        if(pathError!=null||!TunnelSafety.modelClear(l,b)||target==null
                || !dev.xiaoye.doraemon.compat.CompatRules.mayAccess(p,l,BlockPos.containing(target),
                dev.xiaoye.doraemon.compat.CompatAccessEvent.Action.TUNNEL)) {
            if(MESSAGES.getOrDefault(p.getUUID(),0L)<=now) {tell(p,"bedrock".equals(pathError)?"bedrock":"blocked");MESSAGES.put(p.getUUID(),now+20);}
            return false;
        }
        // Share the exact spatial transform used by the view and by door traversal. Straight ring
        // endpoints have opposite normals, so this remains the identity and preserves existing flight.
        Vec3 velocity=dev.xiaoye.doraemon.portal.PortalLinks.ringConnection(l,t,ring.second()).vector(TunnelMovement.velocity(p));
        // A last-moment direction reversal can leave an older observed velocity pointing into the exit wall.
        double towardWall=velocity.dot(b.n());
        if(towardWall<0)velocity=velocity.subtract(b.n().scale(towardWall));
        float fall=p.fallDistance;
        COOLDOWN.put(p.getUUID(),now+TunnelTuning.TRAVEL_COOLDOWN);
        EXIT_LOCKS.put(p.getUUID(),new ExitLock(t.id(),b));
        p.teleportTo(l,target.x,target.y,target.z,p.getYRot(),p.getXRot());
        // End normals are opposite on a straight axis: world-space velocity needs no rotation.
        p.setDeltaMovement(velocity);p.fallDistance=fall;
        FlightController.afterTunnelTravel(p,velocity);
        dev.xiaoye.doraemon.gravitypaint.GravityManager.afterTravel(p, false);
        TunnelMovement.clear(p);
        p.connection.send(new ClientboundSetEntityMotionPacket(p));
        boolean broken = dev.xiaoye.doraemon.equipment.GadgetDurability.use(t.item(), p, 1,
                player -> {});
        TunnelData.get(l).setDirty();
        if (broken) {
            l.playSound(null, t.a().center().x, t.a().center().y, t.a().center().z,
                    net.minecraft.sounds.SoundEvents.ITEM_BREAK, net.minecraft.sounds.SoundSource.BLOCKS, 1.0F, 1.0F);
            TunnelData.get(l).retire(t.id());
            for (boolean second : new boolean[]{false, true}) {
                var end = l.getEntity(t.entityId(second));
                if (end != null) end.discard();
            }
        }
        return true;
    }
    private static void releaseExit(ServerPlayer p) {
        var lock=EXIT_LOCKS.get(p.getUUID());
        if(lock!=null&&!p.getBoundingBox().intersects(lock.end.triggerBounds().inflate(.03)))EXIT_LOCKS.remove(p.getUUID());
    }
    @SubscribeEvent public static void playerTick(TickEvent.PlayerTickEvent e) {
        if(e.phase==TickEvent.Phase.END&&e.player instanceof ServerPlayer p)releaseExit(p);
    }
    @SubscribeEvent public static void tick(TickEvent.LevelTickEvent event) {
        if(event.phase!=TickEvent.Phase.END||!(event.level instanceof ServerLevel l)||l.getGameTime()%40!=0)return;
        // Repair missing visual proxies only in fully ticking chunks; never force-load distant chunks.
        for(var t:TunnelData.get(l).all())for(boolean second:new boolean[]{false,true}) {
            var pos=BlockPos.containing(t.end(second).center());
            if(l.isPositionEntityTicking(pos)&&l.getEntity(t.entityId(second))==null) {
                var e=new RingEndpoint(GadgetRegistry.RING_ENDPOINT.get(),l);e.configure(t,second);l.addFreshEntity(e);
            }
        }
    }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent e) {COOLDOWN.remove(e.getEntity().getUUID());MESSAGES.remove(e.getEntity().getUUID());EXIT_LOCKS.remove(e.getEntity().getUUID());TunnelMovement.clear(e.getEntity());}
    @SubscribeEvent public static void dimension(PlayerEvent.PlayerChangedDimensionEvent e) {COOLDOWN.remove(e.getEntity().getUUID());EXIT_LOCKS.remove(e.getEntity().getUUID());TunnelMovement.clear(e.getEntity());}
    @SubscribeEvent public static void stopped(ServerStoppedEvent e) {COOLDOWN.clear();MESSAGES.clear();EXIT_LOCKS.clear();TunnelMovement.reset();}
    private TunnelService() {}
}
