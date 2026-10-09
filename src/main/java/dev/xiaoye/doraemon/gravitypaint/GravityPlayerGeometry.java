package dev.xiaoye.doraemon.gravitypaint;

import net.minecraft.core.Direction;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** 倾斜重力下玩家的脚点、碰撞箱与视点使用同一个坐标约定。 */
public final class GravityPlayerGeometry {
    public static AABB box(Player player, Vec3 feet, Direction gravity) {
        return box(feet, gravity, player.getBbWidth(), player.getBbHeight());
    }

    public static AABB poseBox(Player player, Pose pose, Direction gravity) {
        EntityDimensions current = player.getDimensions(player.getPose());
        EntityDimensions candidate = player.getDimensions(pose);
        return box(player.position(), gravity,
                candidate.width * player.getBbWidth() / current.width,
                candidate.height * player.getBbHeight() / current.height);
    }

    public static AABB box(Vec3 feet, Direction gravity, double width, double height) {
        double half = width / 2.0D;
        return switch (gravity) {
            case UP -> new AABB(feet.x - half, feet.y - height, feet.z - half,
                    feet.x + half, feet.y, feet.z + half);
            case WEST -> new AABB(feet.x, feet.y - half, feet.z - half,
                    feet.x + height, feet.y + half, feet.z + half);
            case EAST -> new AABB(feet.x - height, feet.y - half, feet.z - half,
                    feet.x, feet.y + half, feet.z + half);
            case NORTH -> new AABB(feet.x - half, feet.y - half, feet.z,
                    feet.x + half, feet.y + half, feet.z + height);
            case SOUTH -> new AABB(feet.x - half, feet.y - half, feet.z - height,
                    feet.x + half, feet.y + half, feet.z);
            default -> new AABB(feet.x - half, feet.y, feet.z - half,
                    feet.x + half, feet.y + height, feet.z + half);
        };
    }

    /** 在转向新主观地面时，以旧碰撞箱中心为基准，把脚点贴到新表面。 */
    public static Vec3 feetOnSurface(Player player, PaintSurface surface) {
        Vec3 center = player.getBoundingBox().getCenter();
        double halfHeight = player.getBbHeight() / 2.0D;
        Vec3 feet = center.subtract(GravityDirectionUtil.up(surface.gravity()).scale(halfHeight));
        // surface.normal() 与主观上方同向，故始终留 0.001 格的外侧余量。
        double coordinate = surface.plane() + 0.001D * surface.face().getAxisDirection().getStep();
        return switch (surface.face().getAxis()) {
            case X -> new Vec3(coordinate, feet.y, feet.z);
            case Y -> new Vec3(feet.x, coordinate, feet.z);
            case Z -> new Vec3(feet.x, feet.y, coordinate);
        };
    }

    /** 离开油漆时保持碰撞箱中心不变，再把位置换回原版脚点。 */
    public static Vec3 ordinaryFeet(Player player) {
        Vec3 center = player.getBoundingBox().getCenter();
        double halfHeight = player.getBbHeight() / 2.0D;
        return center.add(0.0D, -halfHeight, 0.0D);
    }

    /** Never change orientation unless the entire new body fits in already loaded space. */
    public static boolean fits(Player player, Vec3 feet, Direction gravity) {
        AABB bounds = box(player, feet, gravity).deflate(1.0E-5D);
        return player.level().hasChunksAt(net.minecraft.core.BlockPos.containing(bounds.minX, bounds.minY, bounds.minZ),
                net.minecraft.core.BlockPos.containing(bounds.maxX, bounds.maxY, bounds.maxZ))
                && player.level().getWorldBorder().isWithinBounds(bounds)
                && player.level().noCollision(player, bounds);
    }

    public static Vec3 safeOrdinaryFeet(Player player) {
        Vec3 origin = ordinaryFeet(player);
        if (fits(player, origin, Direction.DOWN)) return origin;
        // Search in every direction, nearest first; a blocked search must not commit its origin.
        double radius = Math.min(8.0D, Math.max(2.0D, player.getBbHeight()));
        for (double distance = 0.25D; distance <= radius; distance += 0.25D) {
            for (Direction direction : Direction.values()) {
                Vec3 candidate = origin.add(Vec3.atLowerCornerOf(direction.getNormal()).scale(distance));
                if (fits(player, candidate, Direction.DOWN)) return candidate;
            }
        }
        return null;
    }

    /** Same eight eye samples as the block overlay, expressed in the player's frame. */
    public static net.minecraft.core.BlockPos viewBlockingBlock(Player player, Vec3 eye) {
        Direction gravity = GravityManager.gravityOf(player);
        for (int i = 0; i < 8; i++) {
            Vec3 offset = new Vec3(((i & 1) - 0.5D) * player.getBbWidth() * 0.8D,
                    (((i >> 1) & 1) - 0.5D) * 0.1D,
                    (((i >> 2) & 1) - 0.5D) * player.getBbWidth() * 0.8D);
            var pos = net.minecraft.core.BlockPos.containing(eye.add(GravityDirectionUtil.toWorld(offset, gravity)));
            var block = player.level().getBlockState(pos);
            if (block.getRenderShape() != net.minecraft.world.level.block.RenderShape.INVISIBLE
                    && block.isViewBlocking(player.level(), pos)) return pos;
        }
        return null;
    }

    private GravityPlayerGeometry() {}
}
