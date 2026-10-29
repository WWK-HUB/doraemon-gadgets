package dev.xiaoye.doraemon.gravitypaint;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** 刷漆的方块条件，以及服务端/客户端统一的油漆查询。 */
public final class GravityPaintRules {
    /**
     * 第一版只支持碰撞形状为完整立方体、且该面是稳定实心面的普通固体方块
     * （石头、泥土、木头、木板、矿石、玻璃、羊毛等普通建筑方块）。
     * 楼梯、台阶等特殊形状方块留给后续版本。
     */
    public static boolean canPaint(BlockGetter level, BlockPos pos, Direction face) {
        BlockState state = level.getBlockState(pos);
        if (!dev.xiaoye.doraemon.compat.CompatRules.blockAllowed(state,
                dev.xiaoye.doraemon.compat.CompatTags.PAINT_ALLOWED, dev.xiaoye.doraemon.compat.CompatTags.PAINT_DENIED)) return false;
        if (!state.isCollisionShapeFullBlock(level, pos)) return false;
        return state.isFaceSturdy(level, pos, face);
    }

    /** 该方块是否还有油漆，并且仍然满足刷漆条件。 */
    public static boolean isPainted(Level level, BlockPos pos, Direction face) {
        return (maskAt(level, pos) & GravityPaintData.bit(face)) != 0;
    }

    /** Live conservative check: a populated chunk still requires the normal per-block validation. */
    public static boolean hasPaintInArea(Level level, int minX, int minZ, int maxX, int maxZ) {
        GravityPaintData data = level instanceof ServerLevel server ? GravityPaintData.get(server) : null;
        var dimension = level.dimension().location();
        for (int x = minX >> 4; x <= (maxX >> 4); x++) {
            for (int z = minZ >> 4; z <= (maxZ >> 4); z++) {
                long chunk = ChunkPos.asLong(x, z);
                if (data != null ? data.hasPaintInChunk(chunk) : GravityPaintCache.hasPaintInChunk(dimension, chunk))
                    return true;
            }
        }
        return false;
    }

    /** 六面掩码；方块被破坏或被换成非完整方块后自动返回 0，避免留下幽灵油漆。 */
    public static int maskAt(Level level, BlockPos pos) {
        if (level instanceof ServerLevel server) {
            GravityPaintData data = GravityPaintData.get(server);
            int mask = data.mask(pos);
            if (mask == 0) return 0;
            BlockState state = level.getBlockState(pos);
            if (!state.isCollisionShapeFullBlock(level, pos)) return 0;
            return data.matchesBlock(pos, state) ? mask : 0;
        }
        int mask = GravityPaintCache.mask(level.dimension().location(), pos);
        if (mask == 0) return 0;
        return level.getBlockState(pos).isCollisionShapeFullBlock(level, pos) ? mask : 0;
    }

    /** 一个油漆面在世界上占据的矩形范围。 */
    public static AABB faceBounds(BlockPos pos, Direction face) {
        Vec3 normal = Vec3.atLowerCornerOf(face.getNormal());
        double x = pos.getX() + 0.5D + normal.x * 0.5D;
        double y = pos.getY() + 0.5D + normal.y * 0.5D;
        double z = pos.getZ() + 0.5D + normal.z * 0.5D;
        double dx = face.getAxis() == Direction.Axis.X ? 0.0D : 0.5D;
        double dy = face.getAxis() == Direction.Axis.Y ? 0.0D : 0.5D;
        double dz = face.getAxis() == Direction.Axis.Z ? 0.0D : 0.5D;
        return new AABB(x - dx, y - dy, z - dz, x + dx, y + dy, z + dz);
    }

    private GravityPaintRules() {}
}
