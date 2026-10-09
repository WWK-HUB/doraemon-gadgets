package dev.xiaoye.doraemon.gravitypaint;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.fluids.FluidType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.ForgeEventFactory;

/**
 * 掉落物的主观重力：与 {@code ItemEntity.tick} 等价，但重力、阻力、反弹、落地判断
 * 全部换到主观坐标系，所以扔到刷了油漆的墙上也会像落在地上一样停住。
 */
public final class GravityItemPhysics {
    static void tick(ItemEntity item, GravityState state) {
        if (item.getItem().onEntityItemUpdate(item)) return;
        if (item.getItem().isEmpty()) {
            item.discard();
            return;
        }
        Direction gravity = state.gravity();
        Vec3 down = state.down();
        item.baseTick();
        if (item.pickupDelay > 0 && item.pickupDelay != 32767) --item.pickupDelay;

        item.xo = item.getX();
        item.yo = item.getY();
        item.zo = item.getZ();
        Vec3 previous = item.getDeltaMovement();
        float eye = item.getEyeHeight() - 0.11111111F;
        FluidType fluidType = item.getMaxHeightFluidType();
        if (!fluidType.isAir() && !fluidType.isVanilla() && item.getFluidTypeHeight(fluidType) > (double) eye) {
            fluidType.setItemMovement(item);
        } else if (item.isInWater() && item.getFluidHeight(FluidTags.WATER) > (double) eye) {
            item.setUnderwaterMovement();
        } else if (item.isInLava() && item.getFluidHeight(FluidTags.LAVA) > (double) eye) {
            item.setUnderLavaMovement();
        } else if (!item.isNoGravity()) {
            // 唯一的重力来源：沿着当前主观下方，而不是世界 Y。
            item.setDeltaMovement(item.getDeltaMovement().add(down.scale(0.04D)));
        }

        if (item.level().isClientSide) {
            item.noPhysics = false;
        } else {
            item.noPhysics = !item.level().noCollision(item, item.getBoundingBox().deflate(1.0E-7D));
            if (item.noPhysics) {
                moveTowardsClosestSpace(item, item.getX(),
                        (item.getBoundingBox().minY + item.getBoundingBox().maxY) / 2.0D, item.getZ());
            }
        }

        if (!item.onGround() || item.getDeltaMovement().horizontalDistanceSqr() > 1.0E-5D
                || (item.tickCount + item.getId()) % 4 == 0) {
            Vec3 intended = item.getDeltaMovement();
            Vec3 before = item.position();
            item.move(MoverType.SELF, intended);
            Vec3 moved = item.position().subtract(before);
            double intendedAlong = intended.dot(down);
            double movedAlong = moved.dot(down);
            boolean grounded = intendedAlong > 1.0E-7D && intendedAlong - movedAlong > 1.0E-7D;
            item.setOnGroundWithKnownMovement(grounded, item.getDeltaMovement());
            item.verticalCollisionBelow = grounded;
            state.setGrounded(grounded);
            state.setBlockedMask(blockedMask(intended, moved));

            float drag = 0.98F;
            if (grounded) drag = blockFriction(item, down) * 0.98F;
            item.setDeltaMovement(GravityDirectionUtil.scaleAxes(item.getDeltaMovement(), gravity, drag, 0.98D));
            if (grounded) {
                double along = item.getDeltaMovement().dot(down);
                if (along > 0.0D) {
                    // 原版落地反弹：沿主观竖直方向反向并减半。
                    item.setDeltaMovement(GravityDirectionUtil.withAlong(item.getDeltaMovement(), gravity, -along * 0.5D));
                }
            }
        }

        boolean moved = Mth.floor(item.xo) != Mth.floor(item.getX())
                || Mth.floor(item.yo) != Mth.floor(item.getY())
                || Mth.floor(item.zo) != Mth.floor(item.getZ());
        int interval = moved ? 2 : 40;
        if (item.tickCount % interval == 0 && !item.level().isClientSide && item.isMergable()) {
            item.mergeWithNeighbours();
        }

        if (item.age != -32768) ++item.age;

        item.hasImpulse |= item.updateInWaterStateAndDoFluidPushing();
        if (!item.level().isClientSide) {
            double change = item.getDeltaMovement().subtract(previous).lengthSqr();
            if (change > 0.01D) item.hasImpulse = true;
        }

        ItemStack stack = item.getItem();
        if (!item.level().isClientSide && item.age >= item.lifespan) {
            int hook = ForgeEventFactory.onItemExpire(item, stack);
            if (hook < 0) item.discard(); else item.lifespan += hook;
        }
        if (stack.isEmpty() && !item.isRemoved()) item.discard();
    }

    /** 原版 {@code Entity.moveTowardsClosestSpace} 的等价实现（只用公开 API）。 */
    private static void moveTowardsClosestSpace(ItemEntity item, double x, double y, double z) {
        BlockPos pos = BlockPos.containing(x, y, z);
        Vec3 local = new Vec3(x - pos.getX(), y - pos.getY(), z - pos.getZ());
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        Direction best = null;
        double bestDistance = Double.MAX_VALUE;
        for (Direction direction : Direction.values()) {
            cursor.setWithOffset(pos, direction);
            if (item.level().getBlockState(cursor).isFaceSturdy(item.level(), cursor, direction.getOpposite())) continue;
            double offset = local.get(direction.getAxis());
            double distance = direction.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1.0D - offset : offset;
            if (distance < bestDistance) {
                bestDistance = distance;
                best = direction;
            }
        }
        if (best == null) return;
        float push = item.level().random.nextFloat() * 0.2F + 0.1F;
        Vec3 normal = Vec3.atLowerCornerOf(best.getNormal());
        Vec3 velocity = item.getDeltaMovement().scale(0.75D);
        item.setDeltaMovement(GravityDirectionUtil.project(velocity, normal).add(normal.scale(push)));
    }

    private static int blockedMask(Vec3 intended, Vec3 moved) {
        double eps = 1.0E-7D;
        int mask = 0;
        if (intended.x - moved.x > eps) mask |= GravityPaintData.bit(Direction.WEST);
        if (moved.x - intended.x > eps) mask |= GravityPaintData.bit(Direction.EAST);
        if (intended.y - moved.y > eps) mask |= GravityPaintData.bit(Direction.DOWN);
        if (moved.y - intended.y > eps) mask |= GravityPaintData.bit(Direction.UP);
        if (intended.z - moved.z > eps) mask |= GravityPaintData.bit(Direction.NORTH);
        if (moved.z - intended.z > eps) mask |= GravityPaintData.bit(Direction.SOUTH);
        return mask;
    }

    private static float blockFriction(ItemEntity item, Vec3 down) {
        BlockPos pos = BlockPos.containing(
                item.getX() + down.x * 0.5D,
                item.getY() - 1.0E-6D + down.y * 0.5D,
                item.getZ() + down.z * 0.5D);
        BlockState state = item.level().getBlockState(pos);
        return state.getFriction(item.level(), pos, item);
    }

    private GravityItemPhysics() {}
}
