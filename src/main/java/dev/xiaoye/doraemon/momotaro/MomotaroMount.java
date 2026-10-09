package dev.xiaoye.doraemon.momotaro;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.FlyingMob;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.animal.Squid;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.animal.Rabbit;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.entity.animal.camel.Camel;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.Vex;
import net.minecraft.world.entity.monster.Shulker;
import net.minecraft.world.entity.monster.Guardian;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * 通用桃太郎骑乘：不要求鞍，并兼容原版的特殊移动方式。
 * <p>
 * 骑手输入在 Mob 的原生移动控制器运行后、travel 前写入。这样普通生物不必每 tick
 * 重新寻路，自定义控制器也不会把骑手输入覆盖；travel、碰撞与攀爬仍由各生物处理。
 */
public final class MomotaroMount {
    /** 正在骑乘该生物的主人（服务端判定）；其余乘客（含其他玩家）永远不算。 */
    public static Player serverRider(Entity vehicle) {
        if (vehicle.level().isClientSide) return null;
        return rider(vehicle);
    }

    /** 双端只读判断：用于原版骑乘兼容与客户端位置插值，不接收客户端速度。 */
    public static Player rider(Entity vehicle) {
        if (!(vehicle instanceof LivingEntity living) || vehicle.getPassengers().isEmpty()) return null;
        if (!MomotaroState.isTamed(living)) return null;
        if (MomotaroRules.support(living) != MomotaroRules.Support.RIDING) return null;
        for (Entity passenger : vehicle.getPassengers()) {
            if (passenger instanceof Player player && player.isAlive() && MomotaroState.isOwner(living, player)) {
                return player;
            }
        }
        return null;
    }

    /** 主人骑乘条件：驯服 + 主人 + 双方状态健康；拒绝叠乘与多骑手。 */
    public static boolean canMount(Player player, Entity target) {
        if (!(target instanceof LivingEntity living) || !living.isAlive() || living.isRemoved()) return false;
        if (MomotaroRules.support(living) != MomotaroRules.Support.RIDING) return false;
        if (!MomotaroState.isTamed(living) || !MomotaroState.isOwner(living, player)) return false;
        if (!player.isAlive() || player.isSpectator() || player.isSleeping() || player.isPassenger()) return false;
        if (player instanceof net.minecraft.server.level.ServerPlayer server && server.isChangingDimension()) return false;
        // 已被其他实体骑着的生物不再当坐骑，也只允许一个骑手，避免实体塔。
        return !living.isPassenger() && !living.isVehicle();
    }

    /** 空手右键驯服生物时调用；成功后原版下坐骑逻辑（Shift 等）全部照常工作。 */
    public static boolean tryMount(Player player, Entity target) {
        if (!canMount(player, target)) return false;
        if (!player.startRiding(target, true)) return false;
        if (target instanceof AbstractHorse horse) {
            horse.setEating(false);
            horse.setStanding(false);
        }
        return true;
    }

    /** 骑乘速度 = 实体自身移动速度属性 × 该生物自己的最大 Goal 速度（逃跑/攻击），不同生物快慢天然不同。 */
    public static float riddenSpeed(LivingEntity mount) {
        double multiplier = Math.max(1.0D, MomotaroState.rideSpeedMultiplier(mount));
        // 潜影贝原版没有行走速度；只在主动骑乘时给予最低地面移动速度。
        double speed = mount.getAttributeValue(Attributes.MOVEMENT_SPEED);
        if (mount instanceof Shulker) speed = Math.max(0.15D, speed);
        return (float) (speed
                * multiplier * MomotaroTuning.RIDE_SPEED_MULTIPLIER);
    }

    /** 在原生控制器运行后应用骑手输入；只用于已驯服且由主人骑乘的 Mob。 */
    public static void steer(Mob mob, Player rider) {
        // A datapack can explicitly hand special mounts back to their native input/animation system.
        if (usesNativeRiding(mob)) return;
        mob.getNavigation().stop();
        mob.setTarget(null);
        if (mob instanceof Creeper creeper) creeper.setSwellDir(-1);
        if (mob instanceof Bat bat) bat.setResting(false);
        if (mob instanceof Camel camel && camel.isCamelSitting()
                && (rider.zza != 0 || rider.xxa != 0 || rider.jumping)) camel.standUp();

        // 带鞍的马、持钓竿的猪/炽足兽仍使用原版客户端骑乘与蓄力跳跃。
        if (mob.getControllingPassenger() == rider) return;

        float yaw = rider.getYRot();
        mob.setYRot(yaw);
        mob.yBodyRot = yaw;
        mob.yHeadRot = yaw;

        float forward = rider.zza;
        if (forward < 0.0F) forward *= MomotaroTuning.RIDE_BACKWARD_FACTOR;
        float strafe = rider.xxa * MomotaroTuning.RIDE_STRAFE_FACTOR;
        boolean flying = canFly(mob) && !mob.isInWaterOrBubble();
        boolean swimming = mob.isInWaterOrBubble();
        float pitch = (float) Math.toRadians(rider.getXRot());
        float horizontalForward = flying || swimming ? (float) (forward * Math.cos(pitch)) : forward;
        float vertical = flying || swimming ? (float) (-forward * Math.sin(pitch)) : 0.0F;
        if ((flying || swimming) && rider.jumping) vertical += 1.0F;

        mob.setSpeed(riddenSpeed(mob));
        mob.setXxa(strafe);
        mob.setZza(horizontalForward);
        mob.setYya(Math.min(1.0F, Math.max(-1.0F, vertical)));
        boolean hop = !swimming && mob.onGround() && (forward != 0 || strafe != 0)
                && (mob instanceof Slime || mob instanceof Rabbit);
        if (hop && mob instanceof Rabbit rabbit) rabbit.startJumping();
        mob.setJumping(!flying && (rider.jumping || hop));

        Vec3 direction = riderDirection(yaw, horizontalForward, strafe, vertical);
        if (mob instanceof Squid squid && swimming) {
            // travel 忽略输入，直接使用速度。即时写入避免等待触手脉冲才能转向/起步。
            Vec3 swim = direction.lengthSqr() > 1.0D ? direction.normalize() : direction;
            swim = swim.scale(MomotaroTuning.RIDE_SQUID_SWIM_SPEED
                    * mob.getAttributeValue(Attributes.MOVEMENT_SPEED)
                    / Math.max(0.001D, mob.getAttributeBaseValue(Attributes.MOVEMENT_SPEED)));
            squid.setMovementVector((float) swim.x, (float) swim.y, (float) swim.z);
            squid.setDeltaMovement(swim);
        } else if (!swimming && (mob instanceof WaterAnimal || mob instanceof Guardian)) {
            // 离水扑腾仍保留竖直运动，但其随机水平冲量不再抢走骑手的方向。
            Vec3 land = direction.scale(riddenSpeed(mob) * 0.1D);
            mob.setDeltaMovement(land.x, mob.getDeltaMovement().y, land.z);
        } else if (flying) {
            // 飞行速度在这里统一转向；不再叠加 travel 的相对加速度。
            mob.setXxa(0);
            mob.setYya(0);
            mob.setZza(0);
            steerFlying(mob, direction);
        }
    }

    public static boolean canFly(Mob mob) {
        return mob instanceof FlyingMob || mob.getMoveControl() instanceof FlyingMoveControl
                || mob.getNavigation() instanceof FlyingPathNavigation
                || mob instanceof Bat || mob instanceof Blaze || mob instanceof Vex;
    }

    private static Vec3 riderDirection(float yaw, float forward, float strafe, float vertical) {
        double yawRad = Math.toRadians(yaw);
        double forwardX = -Math.sin(yawRad) * forward;
        double forwardZ = Math.cos(yawRad) * forward;
        double strafeX = Math.cos(yawRad) * strafe;
        double strafeZ = Math.sin(yawRad) * strafe;
        return new Vec3(forwardX + strafeX, vertical, forwardZ + strafeZ);
    }

    private static void steerFlying(Mob mob, Vec3 direction) {
        mob.fallDistance = 0;
        Vec3 motion = mob.getDeltaMovement();
        if (direction.lengthSqr() < 1.0E-4D) {
            mob.setDeltaMovement(motion.scale(MomotaroTuning.RIDE_FLY_IDLE_DAMPING));
            return;
        }
        if (direction.lengthSqr() > 1.0D) direction = direction.normalize();
        double pace = Math.max(MomotaroTuning.RIDE_FLY_MIN_SPEED,
                mob.getAttribute(Attributes.FLYING_SPEED) == null ? riddenSpeed(mob)
                        : mob.getAttributeValue(Attributes.FLYING_SPEED));
        Vec3 turned = motion.lerp(direction.scale(pace), MomotaroTuning.RIDE_FLY_TURN_RESPONSE);
        // 飞行生物在地面也能按空格起飞，持续按住则继续爬升。
        if (direction.y > 0.0D) turned = new Vec3(turned.x,
                Math.max(turned.y, direction.y * MomotaroTuning.RIDE_FLY_MIN_SPEED), turned.z);
        mob.setDeltaMovement(turned);
    }

    /** 骑手座位：骑手脚底 = 当前碰撞箱顶端 - 下沉量；碰撞箱已随体型缩放，天然兼容放大/缩小灯。 */
    public static double seatY(LivingEntity mount, Entity passenger) {
        double sink = Math.min(MomotaroTuning.RIDER_SINK_MAX,
                passenger.getBbHeight() * MomotaroTuning.RIDER_SINK_FACTOR);
        double seat = mount.getY() + mount.getBbHeight() - sink + MomotaroTuning.seatOffset(mount.getType());
        // 缩小到 1/4 以下的生物不再下沉，避免骑手被压进地面
        return Math.max(mount.getY(), seat);
    }

    /** 在原版 {@code positionRider} 钩子里接管座位；返回 false 表示这不是桃太郎坐骑，走原版逻辑。 */
    public static boolean positionRider(Entity vehicle, Entity passenger, Entity.MoveFunction move) {
        if (usesNativeRiding(vehicle)) return false;
        if (!(vehicle instanceof LivingEntity living) || !MomotaroState.isTamed(living)) return false;
        if (!vehicle.hasPassenger(passenger)) return false;
        move.accept(passenger, vehicle.getX(), seatY(living, passenger), vehicle.getZ());
        return true;
    }

    public static boolean usesNativeRiding(Entity entity) {
        if(entity.getType().is(dev.xiaoye.doraemon.compat.CompatTags.NATIVE_RIDING)) return true;
        // A foreign mount exposing its own controlling rider keeps its input and seat hooks.
        var id=net.minecraft.world.entity.EntityType.getKey(entity.getType());
        return !id.getNamespace().equals("minecraft") && entity.getControllingPassenger() instanceof Player player
                && MomotaroState.isOwner(entity,player);
    }

    private MomotaroMount() {}
}
