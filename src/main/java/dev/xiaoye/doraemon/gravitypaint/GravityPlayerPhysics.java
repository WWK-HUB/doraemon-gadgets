package dev.xiaoye.doraemon.gravitypaint;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import java.util.List;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.common.ForgeHooks;
import java.util.UUID;

/**
 * 玩家的主观重力运动：把原版旅行分支改写到当前主观坐标系。
 *
 * <p>碰撞仍使用轴对齐 AABB；输入、台阶、重力、阻力、落地和落距使用主观方向。</p>
 */
public final class GravityPlayerPhysics {
    /** 原版缓降施加在重力属性上的修饰符。 */
    private static final UUID SLOW_FALLING_ID = UUID.fromString("A5B6CF2A-2F7C-31EF-9022-7C3E7D5E6ABA");
    private static final AttributeModifier SLOW_FALLING =
            new AttributeModifier(SLOW_FALLING_ID, "Slow falling acceleration reduction", -0.07D, AttributeModifier.Operation.ADDITION);
    /** 原版冲刺起跳的额外水平速度。 */
    private static final double SPRINT_JUMP_BOOST = 0.2D;

    public static void apply(Player player, GravityState state, Vec3 input) {
        Direction gravity = state.gravity();
        Vec3 down = state.down();
        AttributeInstance attribute = player.getAttribute(ForgeMod.ENTITY_GRAVITY.get());
        Vec3 velocity = player.getDeltaMovement();

        // 缓降只作用在主观竖直方向：和原版一样，按「是否正在朝主观下方移动」开关修饰符。
        boolean falling = velocity.dot(down) >= 0.0D;
        if (attribute != null) {
            if (falling && player.hasEffect(MobEffects.SLOW_FALLING)) {
                if (!attribute.hasModifier(SLOW_FALLING)) attribute.addTransientModifier(SLOW_FALLING);
            } else if (attribute.hasModifier(SLOW_FALLING)) {
                attribute.removeModifier(SLOW_FALLING);
            }
        }
        double gravityAccel = attribute == null ? 0.08D : attribute.getValue();

        // 输入：与 vanilla 的 moveRelative 等价，但平面是主观地面所在的那个平面。
        float friction = blockFriction(player, down);
        Vec3 wish = GravityDirectionUtil.inputDirection(gravity, player.getYRot(), input);
        if (wish.lengthSqr() > 1.0E-7D) {
            velocity = velocity.add(wish.scale(player.getFrictionInfluencedSpeed(friction)));
        }

        // 速度是世界向量，碰撞与主观台阶由 move 的钩子处理。
        player.setDeltaMovement(velocity);
        Vec3 before = player.position();
        player.move(MoverType.SELF, velocity);
        Vec3 moved = player.position().subtract(before);
        Vec3 actual = player.getDeltaMovement();

        double movedAlong = moved.dot(down);
        boolean grounded = player.onGround();

        // 漂浮 / 重力 / 阻力，全部只作用在主观竖直轴上。
        double along = actual.dot(down);
        if (player.hasEffect(MobEffects.LEVITATION)) {
            MobEffectInstance levitation = player.getEffect(MobEffects.LEVITATION);
            double target = -0.05D * (levitation == null ? 1 : levitation.getAmplifier() + 1);
            along += (target - along) * 0.2D;
        } else if (!player.isNoGravity()) {
            along += gravityAccel;
        }
        float drag = grounded ? friction * 0.91F : 0.91F;
        Vec3 plane = GravityDirectionUtil.project(actual, down).scale(drag);
        player.setDeltaMovement(plane.add(down.scale(along * 0.98D)));

        applyFallDistance(player, state, grounded, movedAlong);
        player.calculateEntityAnimation(false);
    }

    /** Creative flight keeps its speed/drag, with vertical input supplied in the local frame. */
    public static void fly(Player player, GravityState state, Vec3 input) {
        float speed = player.getAbilities().getFlyingSpeed() * (player.isSprinting() ? 2.0F : 1.0F);
        Vec3 motion = player.getDeltaMovement().add(
                GravityDirectionUtil.inputDirection(state.gravity(), player.getYRot(), input).scale(speed));
        player.setDeltaMovement(motion);
        player.move(MoverType.SELF, motion);
        player.setDeltaMovement(GravityDirectionUtil.scaleAxes(player.getDeltaMovement(), state.gravity(), 0.91D, 0.6D));
        player.resetFallDistance();
        state.setFallDistance(0);
        player.calculateEntityAnimation(true);
    }

    /** Vanilla elytra integration in local coordinates, followed by world-space collision. */
    public static void glide(Player player, GravityState state) {
        Vec3 motion = GravityDirectionUtil.toLocal(player.getDeltaMovement(), state.gravity());
        Vec3 look = Vec3.directionFromRotation(player.getXRot(), player.getYRot());
        double pitch = Math.toRadians(player.getXRot());
        double horizontalLook = look.horizontalDistance();
        double speed = motion.horizontalDistance();
        double lift = Math.cos(pitch) * Math.cos(pitch) * Math.min(1.0D, look.length() / 0.4D);
        double acceleration = player.getAttributeValue(ForgeMod.ENTITY_GRAVITY.get());
        motion = motion.add(0, acceleration * (-1.0D + lift * 0.75D), 0);
        if (motion.y < 0 && horizontalLook > 0) {
            double amount = motion.y * -0.1D * lift;
            motion = motion.add(look.x * amount / horizontalLook, amount, look.z * amount / horizontalLook);
        }
        if (pitch < 0 && horizontalLook > 0) {
            double amount = speed * -Math.sin(pitch) * 0.04D;
            motion = motion.add(-look.x * amount / horizontalLook, amount * 3.2D, -look.z * amount / horizontalLook);
        }
        if (horizontalLook > 0) motion = motion.add((look.x / horizontalLook * speed - motion.x) * 0.1D,
                0, (look.z / horizontalLook * speed - motion.z) * 0.1D);
        motion = GravityDirectionUtil.toWorld(motion.multiply(0.99D, 0.98D, 0.99D), state.gravity());
        player.setDeltaMovement(motion);
        player.move(MoverType.SELF, motion);
        player.resetFallDistance();
        state.setFallDistance(0);
        player.calculateEntityAnimation(true);
    }

    /** Called after every Entity.move, including server movement-packet validation. */
    public static void afterMove(Player player, Vec3 before, Vec3 intended) {
        GravityState state = GravityManager.peek(player);
        if (state == null) return;
        Vec3 moved = player.position().subtract(before);
        state.setBlockedMask(blockedMask(intended, moved));
        if (!state.tilted()) return;
        Vec3 down = state.down();
        Vec3 blocked = intended.subtract(moved);
        boolean vertical = Math.abs(blocked.dot(down)) > 1.0E-7D;
        boolean grounded = intended.dot(down) > 1.0E-7D && blocked.dot(down) > 1.0E-7D;
        player.verticalCollision = vertical;
        player.verticalCollisionBelow = grounded;
        player.horizontalCollision = GravityDirectionUtil.project(blocked, down).lengthSqr() > 1.0E-12D;
        player.minorHorizontalCollision = false;
        // Creative flight must not be disabled by LocalPlayer's world-ground auto-landing.
        player.setOnGroundWithKnownMovement(grounded && !player.getAbilities().flying, moved);
        state.setGrounded(grounded);
        state.setBlockedMask(blockedMask(intended, moved));
    }

    public static Vec3 backOffFromEdge(Player player, Vec3 motion, MoverType type) {
        Direction gravity = GravityManager.gravityOf(player);
        Vec3 local = GravityDirectionUtil.toLocal(motion, gravity);
        if (player.getAbilities().flying || !player.isShiftKeyDown() || local.y > 0
                || (type != MoverType.SELF && type != MoverType.PLAYER) || !player.onGround()) return motion;
        double x = local.x, z = local.z;
        double step = player.getStepHeight();
        while (x != 0 && unsupported(player, gravity, new Vec3(x, -step, 0))) x = towardZero(x);
        while (z != 0 && unsupported(player, gravity, new Vec3(0, -step, z))) z = towardZero(z);
        while (x != 0 && z != 0 && unsupported(player, gravity, new Vec3(x, -step, z))) {
            x = towardZero(x); z = towardZero(z);
        }
        return GravityDirectionUtil.toWorld(new Vec3(x, local.y, z), gravity);
    }

    private static boolean unsupported(Player player, Direction gravity, Vec3 local) {
        return player.level().noCollision(player, player.getBoundingBox().move(GravityDirectionUtil.toWorld(local, gravity)));
    }

    private static double towardZero(double value) {
        return Math.abs(value) <= 0.05D ? 0 : value - Math.copySign(0.05D, value);
    }

    /** Axis-aligned collision remains vanilla; the step attempt is along subjective up. */
    public static Vec3 collide(Player player, Vec3 motion) {
        AABB box = player.getBoundingBox();
        Direction gravity = GravityManager.gravityOf(player);
        Vec3 up = GravityDirectionUtil.up(gravity);
        double step = GravityManager.paintedStepHeight(player, motion, player.getStepHeight());
        List<VoxelShape> entities = player.level().getEntityCollisions(player,
                box.expandTowards(motion).expandTowards(up.scale(step)));
        Vec3 clipped = clip(player, box, motion, entities);
        Vec3 plane = GravityDirectionUtil.project(motion, up);
        Vec3 clippedPlane = GravityDirectionUtil.project(clipped, up);
        double rising = motion.dot(up);
        if (rising > GravityPaintTuning.CONTACT_EPS && rising <= 1.001D && player.getStepHeight() > 0
                && GravityManager.hasPaintedUpStep(player, plane)) {
            // A movement packet contains the completed step. Vanilla clips world Y first,
            // which can erase walking along a wall before its sideways rise is processed.
            Vec3 rise = clip(player, box, up.scale(rising), entities);
            Vec3 across = clip(player, box.move(rise), plane, entities);
            if (across.lengthSqr() > clippedPlane.lengthSqr()) {
                clipped = rise.add(across);
                clippedPlane = across;
            }
        }
        boolean grounded = player.onGround() || (motion.dot(up) < 0 && clipped.dot(up) > motion.dot(up));
        if (step <= 0 || !grounded || player.getAbilities().flying || player.isFallFlying()
                || plane.distanceToSqr(clippedPlane) < 1.0E-12D) return clipped;
        Vec3 rise = clip(player, box, up.scale(step), entities);
        Vec3 across = clip(player, box.move(rise), plane, entities);
        if (across.lengthSqr() <= clippedPlane.lengthSqr()) return clipped;
        Vec3 settle = clip(player, box.move(rise).move(across),
                up.scale(motion.dot(up) - rise.dot(up)), entities);
        return rise.add(across).add(settle);
    }

    private static Vec3 clip(Player player, AABB box, Vec3 motion, List<VoxelShape> entities) {
        return Entity.collideBoundingBox(player, motion, box, player.level(), entities);
    }

    /** Tilted players are pushed only when their actual body intersects a suffocating block. */
    public static void pushOut(Player player) {
        AABB box = player.getBoundingBox().deflate(1.0E-5D);
        if (!player.level().collidesWithSuffocatingBlock(player, box)) return;
        for (double distance = 0.1D; distance <= 2.0D; distance += 0.1D) {
            for (Direction direction : Direction.values()) {
                Vec3 normal = Vec3.atLowerCornerOf(direction.getNormal());
                if (player.level().noCollision(player, box.move(normal.scale(distance)))) {
                    Vec3 velocity = player.getDeltaMovement();
                    player.setDeltaMovement(GravityDirectionUtil.project(velocity, normal).add(normal.scale(0.1D)));
                    return;
                }
            }
        }
    }

    /** Fall Distance 按主观竖直方向的真实位移累计，落地时照原版规则结算（含着陆方块的 fallOn）。 */
    private static void applyFallDistance(Player player, GravityState state, boolean grounded, double movedAlong) {
        if (player.hasEffect(MobEffects.SLOW_FALLING) || player.hasEffect(MobEffects.LEVITATION)) {
            state.setFallDistance(0.0F);
            player.resetFallDistance();
            return;
        }
        if (grounded) {
            state.setFallDistance(0.0F);
            player.resetFallDistance();
            return;
        }
        if (movedAlong > 0.0D) state.addFall(movedAlong);
        // 原版 move() 里会按世界 Y 累计 Fall Distance，这里用主观数值覆盖，避免横向行走被判成坠落。
        player.fallDistance = state.fallDistance();
    }

    /** 着陆伤害只在服务端结算；客户端仅预测运动与落距显示。 */
    public static void land(Player player, GravityState state, float fall) {
        if (fall <= 3.0F) return;
        Vec3 down = state.down();
        BlockPos landing = BlockPos.containing(
                player.getX() + down.x * 0.5D,
                player.getY() - 1.0E-6D + down.y * 0.5D,
                player.getZ() + down.z * 0.5D);
        BlockState landingState = player.level().getBlockState(landing);
        landingState.getBlock().fallOn(player.level(), landingState, landing, player, fall);
    }

    /** 本 tick 实际被挡住的方向，位掩码就是阻挡面的法向量（用来判断是否正压着某个油漆面）。 */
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

    /** 主观「脚下」的方块摩擦系数。 */
    private static float blockFriction(Player player, Vec3 down) {
        BlockPos pos = BlockPos.containing(
                player.getX() + down.x * 0.5D,
                player.getY() - 1.0E-6D + down.y * 0.5D,
                player.getZ() + down.z * 0.5D);
        BlockState state = player.level().getBlockState(pos);
        return state.getFriction(player.level(), pos, player);
    }

    /**
     * 跳跃：始终沿当前重力方向的反方向，力度与原版一致（含跳跃提升）。
     *
     * @return true 表示这次跳跃已由重力油漆处理
     */
    public static boolean jump(LivingEntity entity) {
        if (!(entity instanceof Player player)) return false;
        GravityState state = GravityManager.peek(player);
        if (state == null || !state.tilted()) return false;
        // Server movement packets infer jumps from world Y, which is not our up axis.
        // The actual displacement is still validated by the server's normal collision path.
        if (!player.isControlledByLocalInstance() || !player.onGround()) return true;
        Direction gravity = state.gravity();
        Vec3 down = state.down();
        Vec3 plane = GravityDirectionUtil.project(player.getDeltaMovement(), down);
        if (player.isSprinting()) {
            Vec3 forward = GravityDirectionUtil.inputDirection(gravity, player.getYRot(), new Vec3(0.0D, 0.0D, 1.0D));
            if (forward.lengthSqr() > 1.0E-7D) plane = plane.add(forward.normalize().scale(SPRINT_JUMP_BOOST));
        }
        // 主观竖直速度直接替换成跳跃初速度：跳起后仍然受同一方向的油漆重力，会被拉回同一个面。
        player.setDeltaMovement(plane.add(down.scale(-player.getJumpPower())));
        player.hasImpulse = true;
        ForgeHooks.onLivingJump(player);
        return true;
    }

    private GravityPlayerPhysics() {}
}
