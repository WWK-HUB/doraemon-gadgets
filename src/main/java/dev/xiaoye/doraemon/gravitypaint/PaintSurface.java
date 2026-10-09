package dev.xiaoye.doraemon.gravitypaint;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 一个已经刷上油漆的方块面，以及它和实体包围盒之间的接触量。
 *
 * <p>{@code gap} 是沿面法向量算出的「向外间隙」：0 表示紧贴表面，正数表示悬在表面外侧，
 * 负数表示已经陷进方块里。</p>
 */
public record PaintSurface(BlockPos pos, Direction face) {
    public Direction gravity() { return face.getOpposite(); }

    public Vec3 normal() { return Vec3.atLowerCornerOf(face.getNormal()); }

    /** 面所在平面沿该轴的坐标。 */
    public double plane() {
        int base = switch (face.getAxis()) {
            case X -> pos.getX();
            case Y -> pos.getY();
            case Z -> pos.getZ();
        };
        return face.getAxisDirection() == Direction.AxisDirection.POSITIVE ? base + 1.0D : base;
    }

    public double gap(AABB box) {
        return switch (face.getAxis()) {
            case X -> face.getAxisDirection() == Direction.AxisDirection.POSITIVE
                    ? box.minX - plane() : plane() - box.maxX;
            case Y -> face.getAxisDirection() == Direction.AxisDirection.POSITIVE
                    ? box.minY - plane() : plane() - box.maxY;
            case Z -> face.getAxisDirection() == Direction.AxisDirection.POSITIVE
                    ? box.minZ - plane() : plane() - box.maxZ;
        };
    }

    /** 包围盒是否落在面矩形范围内（可带余量）。 */
    public boolean overlaps(AABB box, double margin) {
        return switch (face.getAxis()) {
            case X -> box.maxY > pos.getY() - margin && box.minY < pos.getY() + 1.0D + margin
                    && box.maxZ > pos.getZ() - margin && box.minZ < pos.getZ() + 1.0D + margin;
            case Y -> box.maxX > pos.getX() - margin && box.minX < pos.getX() + 1.0D + margin
                    && box.maxZ > pos.getZ() - margin && box.minZ < pos.getZ() + 1.0D + margin;
            case Z -> box.maxX > pos.getX() - margin && box.minX < pos.getX() + 1.0D + margin
                    && box.maxY > pos.getY() - margin && box.minY < pos.getY() + 1.0D + margin;
        };
    }

    /** 隔着这个面还需要多少格才够放下给定包围盒（用于判断能否切换、能否站住）。 */
    public static PaintSurface of(BlockPos pos, Direction face) { return new PaintSurface(pos.immutable(), face); }
}
