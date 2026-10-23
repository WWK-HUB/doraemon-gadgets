package dev.xiaoye.doraemon.portal;

import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** An oriented aperture. The normal points into the accessible side of its world. */
public record PortalSurface(ResourceLocation dimension, Vec3 center, Direction facing,
                            double width, double height, boolean round) {
    public Vec3 normal() { return Vec3.atLowerCornerOf(facing.getNormal()); }
    public Vec3 up() { return facing.getAxis() == Direction.Axis.Y ? new Vec3(0, 0, -1) : new Vec3(0, 1, 0); }
    public Vec3 right() { return up().cross(normal()); }
    public double distance(Vec3 point) { return point.subtract(center).dot(normal()); }
    public Vec3 point(double x, double y) { return center.add(right().scale(x)).add(up().scale(y)); }
    public AABB bounds() {
        Vec3 r = right().scale(width / 2), u = up().scale(height / 2), n = normal().scale(.08);
        double x = Math.abs(r.x) + Math.abs(u.x) + Math.abs(n.x);
        double y = Math.abs(r.y) + Math.abs(u.y) + Math.abs(n.y);
        double z = Math.abs(r.z) + Math.abs(u.z) + Math.abs(n.z);
        return new AABB(center.x-x, center.y-y, center.z-z, center.x+x, center.y+y, center.z+z);
    }
    public void write(FriendlyByteBuf b) {
        b.writeResourceLocation(dimension); b.writeDouble(center.x); b.writeDouble(center.y); b.writeDouble(center.z);
        b.writeEnum(facing); b.writeDouble(width); b.writeDouble(height); b.writeBoolean(round);
    }
    public static PortalSurface read(FriendlyByteBuf b) {
        return new PortalSurface(b.readResourceLocation(), new Vec3(b.readDouble(), b.readDouble(), b.readDouble()),
                b.readEnum(Direction.class), b.readDouble(), b.readDouble(), b.readBoolean());
    }
}
