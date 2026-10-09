package dev.xiaoye.doraemon.throughring;

import net.minecraft.core.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;
import net.minecraft.server.level.ServerLevel;
import dev.xiaoye.doraemon.gravitypaint.GravityManager;
import dev.xiaoye.doraemon.gravitypaint.GravityPlayerGeometry;
import net.minecraft.world.entity.player.Player;

public final class TunnelSafety {
    public record Search(TunnelEnd exit,int length,String error) {}
    public static Vec3 exitPosition(TunnelEnd end,AABB playerBox,Vec3 offset) {
        Vec3 middle=end.center().add(end.tangent(offset)).add(end.n().scale(end.extent(playerBox)+TunnelTuning.EXIT_GAP));
        return middle.add(0,-playerBox.getYsize()/2,0);
    }
    public static AABB at(Vec3 feet,AABB size) {return new AABB(feet.x-size.getXsize()/2,feet.y,feet.z-size.getZsize()/2,feet.x+size.getXsize()/2,feet.y+size.getYsize(),feet.z+size.getZsize()/2);}
    public static Vec3 safeExit(Level l,Entity entity,TunnelEnd end,AABB playerBox) {
        Vec3 centered=exitPosition(end,playerBox,Vec3.ZERO);
        if (entity instanceof Player player) {
            Vec3 middle=end.center().add(end.n().scale(end.extent(playerBox)+TunnelTuning.EXIT_GAP));
            centered=middle.subtract(dev.xiaoye.doraemon.gravitypaint.GravityDirectionUtil.up(GravityManager.gravityOf(player))
                    .scale(player.getBbHeight()/2));
        }
        if(clear(l,entity,exitBox(entity,centered,playerBox)))return centered;
        if(end.normal().getAxis()!=Direction.Axis.Y) {
            // A one-block wall ring can be at feet or head level. The destination still fits the full body.
            for(double y:new double[]{Math.floor(end.center().y)-1,Math.floor(end.center().y)}) {
                Vec3 candidate=new Vec3(centered.x,y,centered.z);
                if(clear(l,entity,exitBox(entity,candidate,playerBox)))return candidate;
            }
        }
        return null;
    }
    private static AABB exitBox(Entity entity,Vec3 feet,AABB size) {
        return entity instanceof Player player ? GravityPlayerGeometry.box(player,feet,GravityManager.gravityOf(player)) : at(feet,size);
    }
    public static boolean clear(Level l,Entity entity,AABB box) {
        if(box.minY<l.getMinBuildHeight()||box.maxY>=l.getMaxBuildHeight()||!l.getWorldBorder().isWithinBounds(box))return false;
        for(BlockPos p:BlockPos.betweenClosed(BlockPos.containing(box.minX,box.minY,box.minZ),BlockPos.containing(box.maxX,box.maxY,box.maxZ))) {
            if(!l.hasChunkAt(p))return false;
            var s=l.getBlockState(p);
            if(!s.getFluidState().isEmpty()||s.is(Blocks.FIRE)||s.is(Blocks.SOUL_FIRE)||s.is(Blocks.CACTUS)||s.is(Blocks.SWEET_BERRY_BUSH)||s.is(Blocks.POWDER_SNOW))return false;
        }
        return l.noCollision(entity,box);
    }
    /** Full actual path of the one-block surface footprint, including all intervening layers. */
    public static String path(Level l,TunnelEnd a,int length) {
        return path(l,a,length,null);
    }
    public static String path(Level l,TunnelEnd a,int length,net.minecraft.server.level.ServerPlayer player) {
        if(length<1||length>TunnelTuning.MAX_PENETRATION_DEPTH)return "distance";
        for(int depth=0;depth<length;depth++) {
            String error=layer(l,a,depth,player);if(error!=null)return error;
        }
        return null;
    }
    private static String layer(Level l,TunnelEnd a,int depth) {
        return layer(l,a,depth,null);
    }
    private static String layer(Level l,TunnelEnd a,int depth,net.minecraft.server.level.ServerPlayer player) {
        Vec3 n=a.n();
            Vec3 c=a.center().subtract(n.scale(depth+.5));
            double r=TunnelTuning.OUTER_RADIUS-1e-6;
            var slab=switch(a.normal().getAxis()) {
                case X -> new AABB(c.x-.49,c.y-r,c.z-r,c.x+.49,c.y+r,c.z+r);
                case Y -> new AABB(c.x-r,c.y-.49,c.z-r,c.x+r,c.y+.49,c.z+r);
                case Z -> new AABB(c.x-r,c.y-r,c.z-.49,c.x+r,c.y+r,c.z+.49);
            };
            for(BlockPos p:BlockPos.betweenClosed(BlockPos.containing(slab.minX,slab.minY,slab.minZ),BlockPos.containing(slab.maxX,slab.maxY,slab.maxZ))) {
                if(p.getY()<l.getMinBuildHeight()||p.getY()>=l.getMaxBuildHeight()||!l.getWorldBorder().isWithinBounds(p))return "bounds";
                if(!l.hasChunkAt(p))return "unloaded";
                if(player!=null && l instanceof ServerLevel server && !dev.xiaoye.doraemon.compat.CompatRules.mayAccess(
                        player,server,p,dev.xiaoye.doraemon.compat.CompatAccessEvent.Action.TUNNEL)) return "blocked";
                if(l.getBlockState(p).is(Blocks.BEDROCK)
                        || l.getBlockState(p).is(dev.xiaoye.doraemon.compat.CompatTags.IMPENETRABLE))return "bedrock";
            }
        return null;
    }
    public static Search search(Level l,TunnelEnd entry) {
        return search(l,entry,TunnelTuning.DEFAULT_PENETRATION_DEPTH);
    }
    public static Search search(Level l,TunnelEnd entry,int setting) {
        int limit=RingSettings.clamp(setting);
        if(limit==TunnelTuning.AUTO_PENETRATION_DEPTH)limit=TunnelTuning.MAX_PENETRATION_DEPTH;
        AABB player=new AABB(-.3,0,-.3,.3,1.8,.3);
        for(int depth=1;depth<=limit;depth++) {
            var end=new TunnelEnd(entry.center().subtract(entry.n().scale(depth)),entry.normal().getOpposite());
            loadAround(l,end.center());
            String error=layer(l,entry,depth-1);
            if(error!=null)return new Search(null,0,error);
            if(safeExit(l,null,end,player)!=null&&modelClear(l,end))return new Search(end,depth,null);
        }
        return new Search(null,0,"distance");
    }
    public static boolean modelClear(Level l,TunnelEnd end) {
        var b=end.bounds().move(end.n().scale(.12)).deflate(.01);
        return clear(l,null,b);
    }
    public static void loadAround(Level l,Vec3 center) {
        if(!(l instanceof ServerLevel server)||center.y<l.getMinBuildHeight()||center.y>=l.getMaxBuildHeight()
                ||!l.getWorldBorder().isWithinBounds(BlockPos.containing(center)))return;
        // A narrow strip, loaded as scanning advances; never a 100-by-100 square or permanent ticket.
        for(int cx=(int)Math.floor(center.x-2)>>4;cx<=(int)Math.floor(center.x+2)>>4;cx++)
            for(int cz=(int)Math.floor(center.z-2)>>4;cz<=(int)Math.floor(center.z+2)>>4;cz++)server.getChunk(cx,cz);
    }
    private TunnelSafety() {}
}
