package dev.xiaoye.doraemon.throughring;

import dev.xiaoye.doraemon.network.GadgetNetwork;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.*;
import java.util.*;

/** Directional contact with a small surface box; the player's body need not fit through the ring. */
public final class TunnelMovement {
    private record Motion(Vec3 velocity,long tick) {}
    private static final Map<UUID,Motion> OBSERVED=new HashMap<>();
    // Client latch belongs to the LocalPlayer instance, so reconnects/world changes cannot inherit game-time deadlines.
    private static Player requestingPlayer;
    private static long nextRequest;
    public static Double contactFraction(TunnelEnd end,AABB box,Vec3 motion) {
        if(!Double.isFinite(motion.lengthSqr())||motion.lengthSqr()>TunnelTuning.MAX_STEP*TunnelTuning.MAX_STEP)return null;
        double inward=motion.dot(end.n());if(inward>=-1e-5)return null;
        double from=end.distance(box.getCenter())-end.extent(box);
        if(from<-.035)return null; // reject contact from inside the wall/back of this endpoint
        var trigger=end.triggerBounds().inflate(box.getXsize()/2,box.getYsize()/2,box.getZsize()/2);
        Vec3 start=box.getCenter();
        if(trigger.contains(start))return 0D;
        var contact=trigger.clip(start,start.add(motion));
        return contact.map(point->Math.min(1,point.distanceTo(start)/motion.length())).orElse(null);
    }
    public static boolean approachClear(Level l,Player p,AABB start,Vec3 motion) {
        int steps=Math.max(1,(int)Math.ceil(motion.length()/.15));
        for(int i=1;i<=steps;i++)if(!l.noCollision(p,start.move(motion.scale(i/(double)steps)).deflate(.001)))return false;
        return true;
    }
    public static void beforeMove(Entity entity,MoverType type,Vec3 movement) {
        if(!(entity instanceof Player p)||!p.level().isClientSide||!p.isLocalPlayer()||type!=MoverType.SELF||p.isSpectator()||p.isPassenger())return;
        long now=p.level().getGameTime();
        if(requestingPlayer!=p) {requestingPlayer=p;nextRequest=0;}
        if(nextRequest>now)return;
        for(var ring:p.level().getEntitiesOfClass(RingEndpoint.class,p.getBoundingBox().expandTowards(movement).inflate(.15))) {
            Double contact=ring.tunnelId()==null?null:contactFraction(ring.end(),p.getBoundingBox(),movement);
            if(contact!=null&&approachClear(p.level(),p,p.getBoundingBox(),movement.scale(contact))) {
                GadgetNetwork.tunnelTravel(ring.getId(),movement);
                nextRequest=now+4;return;
            }
        }
        // Vanilla collision is left intact while awaiting the server decision, including blocked exits.
    }
    public static void observed(Entity entity,Vec3 before) {
        if(entity instanceof ServerPlayer p) {
            Vec3 delta=p.position().subtract(before);
            if(delta.lengthSqr()>1e-8&&delta.lengthSqr()<=TunnelTuning.MAX_STEP*TunnelTuning.MAX_STEP)OBSERVED.put(p.getUUID(),new Motion(delta,p.level().getGameTime()));
        }
    }
    public static Vec3 velocity(ServerPlayer p) {
        var observed=OBSERVED.get(p.getUUID());Vec3 current=p.getDeltaMovement();
        if(observed==null||p.level().getGameTime()-observed.tick>5)return current;
        // Server flight integrator owns vertical thrust. Ordinary movement is measured from validated movement.
        double vertical=dev.xiaoye.doraemon.takecopter.FlightController.isThrusting(p)||Math.abs(observed.velocity.y)<1e-6?current.y:observed.velocity.y;
        return new Vec3(observed.velocity.x,vertical,observed.velocity.z);
    }
    public static void clear(Player p) {OBSERVED.remove(p.getUUID());}
    public static void reset() {OBSERVED.clear();}
    private TunnelMovement() {}
}
