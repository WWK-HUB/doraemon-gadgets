package dev.xiaoye.doraemon.adaptationlight;

import dev.xiaoye.doraemon.registry.GadgetRegistry;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;

/**
 * 环境适应的唯一状态判断：目标身上有没有「环境适应」Buff。
 * <p>
 * 水、岩浆、火焰、细雪、黑暗都只问 {@link #isAdapted}，不各自保存一份状态，
 * 所以图标、剩余时间和实际免疫永远同步：Buff 一过，全部适应同时失效。
 */
public final class EnvironmentalAdaptation {
    public static MobEffect effect() {
        return GadgetRegistry.ENVIRONMENTAL_ADAPTATION.get();
    }

    /** 所有环境逻辑的统一入口。 */
    public static boolean isAdapted(LivingEntity entity) {
        return entity != null && entity.hasEffect(effect());
    }

    /** 当前适应 Buff 的实例，没有就是 null。 */
    public static MobEffectInstance instance(LivingEntity entity) {
        return entity == null ? null : entity.getEffect(effect());
    }

    /** 照射成功：没有效果就加上，已经有效果就恢复成完整时长，绝不叠成两条。 */
    public static void apply(LivingEntity target) {
        target.addEffect(new MobEffectInstance(effect(), AdaptationTuning.DURATION_TICKS, 0, false, true, true));
    }

    private EnvironmentalAdaptation() {}
}
