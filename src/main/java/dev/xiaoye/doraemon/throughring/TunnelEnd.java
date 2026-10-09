package dev.xiaoye.doraemon.throughring;

import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.*;

/** Center lies on the unchanged block surface. Normal points out into free space. */
public record TunnelEnd(Vec3 center, Direction normal) {
    public Vec3 n() { return Vec3.atLowerCornerOf(normal.getNormal()); }
    public double distance(Vec3 point) { return point.subtract(center).dot(n()); }
    public double extent(AABB box) {
        return switch(normal.getAxis()) {case X -> box.getXsize()/2; case Y -> box.getYsize()/2; case Z -> box.getZsize()/2;};
    }
    public Vec3 tangent(Vec3 v) { return v.subtract(n().scale(v.dot(n()))); }
    public AABB bounds() {
        return box(TunnelTuning.OUTER_RADIUS,.07);
    }
    public AABB triggerBounds() { return box(TunnelTuning.TRIGGER_HALF_WIDTH,TunnelTuning.TRIGGER_REACH); }
    private AABB box(double r,double t) {
        return switch(normal.getAxis()) {
            case X -> new AABB(center.x-t,center.y-r,center.z-r,center.x+t,center.y+r,center.z+r);
            case Y -> new AABB(center.x-r,center.y-t,center.z-r,center.x+r,center.y+t,center.z+r);
            case Z -> new AABB(center.x-r,center.y-r,center.z-t,center.x+r,center.y+r,center.z+t);
        };
    }
    public CompoundTag save() {
        var t=new CompoundTag();t.putDouble("X",center.x);t.putDouble("Y",center.y);t.putDouble("Z",center.z);t.putInt("Normal",normal.get3DDataValue());return t;
    }
    public static TunnelEnd load(CompoundTag t) {return new TunnelEnd(new Vec3(t.getDouble("X"),t.getDouble("Y"),t.getDouble("Z")),Direction.from3DDataValue(t.getInt("Normal")));}
}
