package dev.xiaoye.doraemon.scale;

import com.mojang.logging.LogUtils;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.fml.loading.FMLEnvironment;
import org.slf4j.Logger;
import java.util.UUID;

/**
 * 体型属性联动：把体型倍率换算成移动速度、跳跃能力与跨步高度。
 * <p>
 * 所有属性都用固定 UUID 的 Attribute Modifier 施加在原版基础值之上，从不改写基础值，
 * 也不覆盖原版最终速度，因此速度药水、缓慢效果、装备与其他 Mod 的属性仍按原版顺序叠加；
 * 体型回到 1x 时精确移除全部体型 Modifier，不留残留。
 * <p>
 * 只在体型变化或实体（重新）加载时调用 {@link #apply}，不做每 tick 重算。
 */
public final class ScaleAttributes {
    /** 压缩后的移动速度倍率，用 MULTIPLY_TOTAL 与原版速度效果相乘叠加。 */
    private static final UUID SPEED_ID = UUID.fromString("b7a3f0a4-5b3a-4a2e-9f2a-6b9f3c1d5e21");
    /** 跨步高度用 ADDITION，附加量相对实体自己的原版跨步高度计算。 */
    private static final UUID STEP_ID = UUID.fromString("1f6c8d52-2f4a-4c8b-9a3d-8e5b7c0d4a63");
    private static final String SPEED_NAME = "doraemon_gadgets:scale_speed";
    private static final String STEP_NAME = "doraemon_gadgets:scale_step";
    /** 跨步倍率上限：4x 以上不再增长，避免一步跨过整栋建筑。 */
    public static final float STEP_MULTIPLIER_CAP = 4.0F;
    /** 缩小时的跨步下限，避免跨步高度退化成 0。 */
    public static final float STEP_MULTIPLIER_FLOOR = 0.25F;
    /** 原版每 tick 竖直积分使用的阻力与默认重力，用于跳跃初速度反解。 */
    private static final double VERTICAL_DRAG = 0.98D;
    private static final double DEFAULT_GRAVITY = 0.08D;
    private static final Logger LOGGER = LogUtils.getLogger();

    /**
     * 统一入口：按实体存档里的体型等级重算所有体型相关属性。
     * 体型为 1x 时等价于 {@link #clear}，因此连续放大/缩小后不会留下任何残留。
     */
    public static void apply(LivingEntity entity) {
        float scale = scale(entity);
        if (scale == 1.0F) {
            clear(entity);
            return;
        }
        set(entity, Attributes.MOVEMENT_SPEED, SPEED_ID, SPEED_NAME, speedMultiplier(scale) - 1.0D, AttributeModifier.Operation.MULTIPLY_TOTAL);
        Attribute stepAttribute = ForgeMod.STEP_HEIGHT_ADDITION.get();
        double stepAmount = stepAmount(entity, scale);
        // 缩小方向是负的附加量，同样要写进去，否则小体型仍能跨过原版高度。
        if (stepAmount == 0.0D) remove(entity, stepAttribute, STEP_ID);
        else set(entity, stepAttribute, STEP_ID, STEP_NAME, stepAmount, AttributeModifier.Operation.ADDITION);
        debug(entity, scale);
    }

    /** 恢复原版：移除全部体型 Modifier。 */
    public static void clear(LivingEntity entity) {
        remove(entity, Attributes.MOVEMENT_SPEED, SPEED_ID);
        remove(entity, ForgeMod.STEP_HEIGHT_ADDITION.get(), STEP_ID);
    }

    /** 当前体型倍率 = 当前体型 / 原始体型。 */
    public static float scale(LivingEntity entity) {
        return EntityScale.multiplier(EntityScale.level(entity));
    }

    public static float speedMultiplier(float scale) {
        return 1.0F + (scale - 1.0F) * 0.10F;
    }

    public static float jumpMultiplier(float scale) {
        return 1.0F + (scale - 1.0F) * 0.08F;
    }

    public static float stepMultiplier(float scale) {
        return Mth.clamp(scale, STEP_MULTIPLIER_FLOOR, STEP_MULTIPLIER_CAP);
    }

    /** 附加在原版跨步高度之上的差值，使最终跨步高度 = 原版 × 跨步倍率。 */
    public static double stepAmount(LivingEntity entity, float scale) {
        return entity.maxUpStep() * (stepMultiplier(scale) - 1.0D);
    }

    /**
     * 跳跃事件里调用：按压缩后的高度倍率反解初速度。
     * 不直接乘初速度，因为原版竖直运动带阻力（v = (v - g) * 0.98），高度与初速度不成正比。
     */
    public static void adjustJump(LivingEntity entity, float scale) {
        if (scale == 1.0F) return;
        var gravity = dev.xiaoye.doraemon.gravitypaint.GravityManager.gravityOf(entity);
        var motion = dev.xiaoye.doraemon.gravitypaint.GravityDirectionUtil.toLocal(entity.getDeltaMovement(), gravity);
        if (motion.y <= 0.0D) return;
        double acceleration = gravity(entity);
        double target = jumpHeight(motion.y, acceleration) * jumpMultiplier(scale);
        entity.setDeltaMovement(dev.xiaoye.doraemon.gravitypaint.GravityDirectionUtil.toWorld(
                new net.minecraft.world.phys.Vec3(motion.x, velocityForHeight(target, acceleration, motion.y), motion.z), gravity));
    }

    /** 顶点高度：按原版每 tick 的积分顺序迭代（先位移，再 v = (v - g) * 0.98）。 */
    public static double jumpHeight(double velocity, double gravity) {
        double height = 0.0D;
        double v = velocity;
        for (int tick = 0; tick < 400 && v > 0.0D; tick++) {
            height += v;
            v = (v - gravity) * VERTICAL_DRAG;
        }
        return height;
    }

    /** 目标顶点高度所需的初速度，二分反解。 */
    private static double velocityForHeight(double targetHeight, double gravity, double vanillaVelocity) {
        double low = 0.0D;
        double high = Math.max(vanillaVelocity, 0.05D);
        while (jumpHeight(high, gravity) < targetHeight && high < 64.0D) high *= 2.0D;
        for (int i = 0; i < 60; i++) {
            double mid = (low + high) * 0.5D;
            if (jumpHeight(mid, gravity) < targetHeight) low = mid;
            else high = mid;
        }
        return (low + high) * 0.5D;
    }

    private static double gravity(LivingEntity entity) {
        AttributeInstance instance = entity.getAttribute(ForgeMod.ENTITY_GRAVITY.get());
        double gravity = instance == null ? DEFAULT_GRAVITY : instance.getValue();
        return gravity > 0.0D ? gravity : DEFAULT_GRAVITY;
    }

    private static void set(LivingEntity entity, Attribute attribute, UUID id, String name, double amount, AttributeModifier.Operation operation) {
        AttributeInstance instance = attribute == null ? null : entity.getAttribute(attribute);
        if (instance == null) return;
        AttributeModifier existing = instance.getModifier(id);
        if (existing != null) {
            if (existing.getAmount() == amount && existing.getOperation() == operation) return;
            instance.removeModifier(id);
        }
        instance.addTransientModifier(new AttributeModifier(id, name, amount, operation));
    }

    private static void remove(LivingEntity entity, Attribute attribute, UUID id) {
        AttributeInstance instance = attribute == null ? null : entity.getAttribute(attribute);
        if (instance != null) instance.removeModifier(id);
    }

    /** 开发环境打印一行应用结果，正式环境完全不输出。 */
    private static void debug(LivingEntity entity, float scale) {
        if (FMLEnvironment.production) return;
        LOGGER.info("Entity: {} | Scale: {} | Movement multiplier: {} | Jump target multiplier: {} | Step height multiplier: {}",
                entity.getName().getString(), scale, speedMultiplier(scale), jumpMultiplier(scale), stepMultiplier(scale));
    }

    private ScaleAttributes() {}
}
