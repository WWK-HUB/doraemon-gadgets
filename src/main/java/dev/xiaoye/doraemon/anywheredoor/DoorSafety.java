package dev.xiaoye.doraemon.anywheredoor;

import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;
import java.util.*;
import dev.xiaoye.doraemon.gravitypaint.GravityManager;
import dev.xiaoye.doraemon.gravitypaint.GravityPlayerGeometry;
import net.minecraft.world.entity.player.Player;

public final class DoorSafety {
    public static final int RADIUS=4, VERTICAL=2;
    public record Destination(BlockPos door, Direction facing, Vec3 exit) {}
    private static final List<BlockPos> OFFSETS=new ArrayList<>();
    static {
        for(int dx=-RADIUS;dx<=RADIUS;dx++) for(int dz=-RADIUS;dz<=RADIUS;dz++) for(int dy=-VERTICAL;dy<=VERTICAL;dy++)
            OFFSETS.add(new BlockPos(dx,dy,dz));
        OFFSETS.sort(Comparator.comparingDouble(p->p.distSqr(BlockPos.ZERO)));
    }
    public static boolean hazardous(BlockState s) {
        return s.is(dev.xiaoye.doraemon.compat.CompatTags.UNSAFE_DESTINATION)
                ||s.is(Blocks.MAGMA_BLOCK)||s.is(Blocks.CAMPFIRE)||s.is(Blocks.SOUL_CAMPFIRE)||s.is(Blocks.CACTUS)
                ||s.is(Blocks.FIRE)||s.is(Blocks.SOUL_FIRE)||s.is(Blocks.POWDER_SNOW)||s.is(Blocks.SWEET_BERRY_BUSH)
                ||s.is(Blocks.WITHER_ROSE)||s.is(Blocks.NETHER_PORTAL)||s.is(Blocks.END_PORTAL)||s.is(Blocks.END_GATEWAY);
    }
    public static boolean supported(ServerLevel l,BlockPos p) {
        BlockState floor=l.getBlockState(p.below());
        return l.getFluidState(p.below()).isEmpty()&&!hazardous(floor)&&floor.isFaceSturdy(l,p.below(),Direction.UP);
    }
    public static boolean doorSpace(ServerLevel l,BlockPos p) {
        if(p.getY()<=l.getMinBuildHeight()||p.getY()+2>l.getMaxBuildHeight()||!l.getWorldBorder().isWithinBounds(new AABB(p).expandTowards(0,1,0))) return false;
        return l.getBlockState(p).isAir()&&l.getBlockState(p.above()).isAir()&&supported(l,p)
                &&l.getEntities(null,new AABB(p).expandTowards(0,1,0)).isEmpty();
    }
    public static Vec3 exit(ServerLevel l,BlockPos door,Direction facing,Entity traveler) {
        // Prefer the saved front. Back and lateral exits provide a bounded fallback.
        for(Direction d:new Direction[]{facing,facing.getOpposite(),facing.getClockWise(),facing.getCounterClockWise()}) {
            BlockPos p=door.relative(d);
            double width=traveler==null?.6:Math.max(.6,traveler.getBbWidth()),height=traveler==null?1.8:Math.max(1.8,traveler.getBbHeight());
            Vec3 v=new Vec3(p.getX()+.5,p.getY(),p.getZ()+.5);
            AABB box=new AABB(v.x-width/2,v.y,v.z-width/2,v.x+width/2,v.y+height,v.z+width/2);
            if(traveler instanceof Player player) {
                // Changing dimensions clears subjective gravity before the destination body is installed.
                Direction gravity=player.level()==l?GravityManager.gravityOf(player):Direction.DOWN;
                Vec3 center=v.add(0,player.getBbHeight()/2,0);
                v=center.subtract(dev.xiaoye.doraemon.gravitypaint.GravityDirectionUtil.up(gravity).scale(player.getBbHeight()/2));
                box=GravityPlayerGeometry.box(player,v,gravity);
            }
            if(box.minY<l.getMinBuildHeight()||box.maxY>l.getMaxBuildHeight()) continue;
            if(!l.getWorldBorder().isWithinBounds(box)||!supported(l,p)||!l.noCollision(traveler,box)||!l.getEntities(traveler,box).isEmpty()) continue;
            boolean safe=true;
            for(BlockPos at:BlockPos.betweenClosed(BlockPos.containing(box.minX,box.minY,box.minZ),BlockPos.containing(box.maxX,box.maxY,box.maxZ)))
                if(!l.getFluidState(at).isEmpty()||hazardous(l.getBlockState(at))) {safe=false;break;}
            if(safe) return v;
        }
        return null;
    }
    public static Destination find(ServerLevel l,Waypoint w,Entity traveler) {
        for(BlockPos offset:OFFSETS) {
            BlockPos pos=w.pos().offset(offset);
            if(!doorSpace(l,pos)) continue;
            Vec3 exit=exit(l,pos,w.facing(),traveler);
            if(exit!=null) return new Destination(pos,w.facing(),exit);
        }
        return null;
    }
    private DoorSafety() {}
}
