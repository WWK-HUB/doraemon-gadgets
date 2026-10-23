package dev.xiaoye.doraemon.portal;

import dev.xiaoye.doraemon.anywheredoor.*;
import dev.xiaoye.doraemon.compat.*;
import dev.xiaoye.doraemon.network.PortalNetwork;
import dev.xiaoye.doraemon.throughring.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public final class PortalLinks {
    public record Target(ServerLevel level,BlockPos pos) {}
    public static Target target(ServerPlayer viewer,PortalNetwork.Query query) {
        var level=viewer.serverLevel();
        if(query.ring()) {
            if(!(level.getEntity(query.endpoint()) instanceof RingEndpoint ring)||ring.tunnelId()==null)return null;
            var t=TunnelData.get(level).find(ring.tunnelId());
            if(t==null||!visibleTo(viewer,ring(level,ring.end())))return null;
            return new Target(level,BlockPos.containing(t.end(!ring.second()).center()));
        }
        if(!level.hasChunkAt(query.door()))return null;
        var d=AnywhereDoorBlock.at(level,query.door());
        if(d==null||d.pairId==null||!visibleTo(viewer,door(level,d.getBlockPos(),d.getBlockState().getValue(AnywhereDoorBlock.FACING))))return null;
        var link=DoorLinkData.get(viewer.server).find(d.pairId);
        var other=link==null?null:link.other(d);if(other==null)return null;
        var remote=viewer.server.getLevel(ResourceKey.create(Registries.DIMENSION,other.dimension()));
        if(remote==null||!CompatRules.mayAccess(viewer,remote,other.pos(),CompatAccessEvent.Action.TELEPORT))return null;
        // Observation has its own access hooks. Travel events belong to an actual transfer;
        // posting them from this per-tick query can repeatedly run other mods' travel effects.
        return new Target(remote,other.pos());
    }
    public static PortalSurface ring(Level level,TunnelEnd end) {
        return new PortalSurface(level.dimension().location(),end.center(),end.normal(),.90,.90,true);
    }
    public static PortalConnection ringConnection(Level level,TunnelData.Tunnel tunnel,boolean second) {
        return new PortalConnection(tunnel.id(),second,ring(level,tunnel.end(second)),ring(level,tunnel.end(!second)));
    }
    public static PortalSurface door(Level level,BlockPos pos,Direction facing) {
        return new PortalSurface(level.dimension().location(),Vec3.atBottomCenterOf(pos).add(0,1,0),facing,.65,1.75,false);
    }
    public static PortalConnection resolve(ServerPlayer viewer,PortalNetwork.Query query) {
        var level=viewer.serverLevel();
        if(query.ring()) {
            if(!(level.getEntity(query.endpoint()) instanceof RingEndpoint ring)||ring.tunnelId()==null)return null;
            var tunnel=TunnelData.get(level).find(ring.tunnelId());
            if(tunnel==null||!ring.getUUID().equals(tunnel.entityId(ring.second())))return null;
            var source=ring(level,tunnel.end(ring.second()));
            if(!visibleTo(viewer,source)||TunnelSafety.path(level,tunnel.a(),tunnel.length(),viewer)!=null)return null;
            var exit=tunnel.end(!ring.second());
            if(!TunnelSafety.modelClear(level,exit)||TunnelSafety.safeExit(level,viewer,exit,viewer.getBoundingBox())==null)return null;
            if(!CompatRules.mayAccess(viewer,level,BlockPos.containing(exit.center()),CompatAccessEvent.Action.TUNNEL))return null;
            return ringConnection(level,tunnel,ring.second());
        }
        if(!level.hasChunkAt(query.door()))return null;
        var source=AnywhereDoorBlock.at(level,query.door());
        if(source==null||source.pairId==null||!source.getBlockState().getValue(AnywhereDoorBlock.OPEN))return null;
        var surface=door(level,source.getBlockPos(),source.getBlockState().getValue(AnywhereDoorBlock.FACING));
        if(!visibleTo(viewer,surface))return null;
        var link=DoorLinkData.get(viewer.server).find(source.pairId);
        var other=link==null?null:link.other(source);if(other==null)return null;
        var target=viewer.server.getLevel(ResourceKey.create(Registries.DIMENSION,other.dimension()));
        if(target==null||!target.hasChunkAt(other.pos()))return null;
        var peer=AnywhereDoorBlock.at(target,other.pos());
        if(!DoorPairService.matches(source,peer)||!CompatRules.mayAccess(viewer,target,other.pos(),CompatAccessEvent.Action.TELEPORT))return null;
        // A freestanding door is visible from both sides; pair the corresponding back faces as well.
        Direction facing=peer.getBlockState().getValue(AnywhereDoorBlock.FACING);
        if(surface.distance(viewer.getEyePosition())<0) {
            surface=door(level,source.getBlockPos(),surface.facing().getOpposite());facing=facing.getOpposite();
        }
        return new PortalConnection(source.pairId,source.doorId.compareTo(peer.doorId)>0,surface,door(target,peer.getBlockPos(),facing));
    }
    private static boolean visibleTo(ServerPlayer p,PortalSurface surface) {
        if(!p.isAlive()||p.isSpectator()||surface.center().distanceToSqr(p.getEyePosition())>24*24
                ||!CompatRules.mayAccess(p,p.serverLevel(),BlockPos.containing(surface.center()),CompatAccessEvent.Action.PORTAL_VIEW))return false;
        Vec3 point=surface.center().add(surface.normal().scale(surface.distance(p.getEyePosition())>=0?.04:-.04));
        var hit=p.level().clip(new net.minecraft.world.level.ClipContext(p.getEyePosition(),point,
                net.minecraft.world.level.ClipContext.Block.COLLIDER,net.minecraft.world.level.ClipContext.Fluid.NONE,p));
        return hit.getType()==net.minecraft.world.phys.HitResult.Type.MISS||hit.getLocation().distanceToSqr(point)<.02;
    }
    private PortalLinks() {}
}
