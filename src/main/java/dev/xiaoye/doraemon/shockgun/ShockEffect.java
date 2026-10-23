package dev.xiaoye.doraemon.shockgun;

import dev.xiaoye.doraemon.mixin.ShockCreeperAccessor;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/**
 * 临时休克状态。效果到期后由原版自动移除，生物立刻恢复原有 AI。
 *
 * <p>移动速度归零、跳跃被拦截，重力、流体、碰撞、乘客关系仍然正常；AI 由
 * {@code ShockMobAiMixin} 在服务端跳过 {@code Mob#serverAiStep}，所以不会出现
 * 永久 NoAI 或丢失驯服 / 职业 / 变种数据的情况。</p>
 */
public class ShockEffect extends MobEffect {
    private static final String SPEED_MODIFIER = "4d2b8f0e-2f61-4a8d-9d1c-6c1f0a7b3e21";
    private static final String FLYING_MODIFIER = "b3f5c7a8-51d2-4c6e-8a0f-2d9e4b7c1a35";

    public ShockEffect() {
        super(MobEffectCategory.HARMFUL, ShockGunTuning.EFFECT_COLOR);
        addAttributeModifier(Attributes.MOVEMENT_SPEED, SPEED_MODIFIER, -1.0D, AttributeModifier.Operation.MULTIPLY_TOTAL);
        addAttributeModifier(Attributes.FLYING_SPEED, FLYING_MODIFIER, -1.0D, AttributeModifier.Operation.MULTIPLY_TOTAL);
    }

    @Override
    public boolean isDurationEffectTick(int duration, int amplifier) {
        return true;
    }

    @Override
    public void applyEffectTick(LivingEntity entity, int amplifier) {
        if (entity.level().isClientSide) {
            spawnSparks(entity);
            return;
        }
        ShockState.stopActions(entity);
        if (entity instanceof Creeper creeper) {
            creeper.setSwellDir(-1);
            ((ShockCreeperAccessor) creeper).doraemon$setSwell(0);
        }
    }

    private static void spawnSparks(LivingEntity entity) {
        if (entity.tickCount % 4 != 0) {
            return;
        }
        RandomSource random = entity.getRandom();
        double width = Math.max(0.4D, entity.getBbWidth());
        double x = entity.getX() + (random.nextDouble() - 0.5D) * width;
        double y = entity.getY() + 0.2D + random.nextDouble() * entity.getBbHeight() * 0.8D;
        double z = entity.getZ() + (random.nextDouble() - 0.5D) * width;
        Vec3 movement = entity.getDeltaMovement();
        entity.level().addParticle(ParticleTypes.ELECTRIC_SPARK, x, y, z,
                movement.x * 0.2D, 0.02D, movement.z * 0.2D);
    }
}
