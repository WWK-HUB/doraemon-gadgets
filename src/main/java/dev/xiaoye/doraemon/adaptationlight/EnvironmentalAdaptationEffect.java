package dev.xiaoye.doraemon.adaptationlight;

import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/**
 * 环境适应的专属 Buff。它是适应状态本身，不是装饰：图标、剩余时间、实际免疫
 * 都来自这一个效果（判断入口见 {@link EnvironmentalAdaptation#isAdapted}）。
 * <p>
 * 每 tick 只做两件和环境伤害同源的事：清掉环境火焰、让冻结进度快速回落。
 * 呼吸与伤害免疫由 {@link AdaptationEvents} 读取同一个 Buff 决定。
 */
public final class EnvironmentalAdaptationEffect extends MobEffect {
    public EnvironmentalAdaptationEffect() {
        super(MobEffectCategory.BENEFICIAL, AdaptationTuning.EFFECT_COLOR);
    }

    /** 每一 tick 都要处理火焰和冻结，所以永远返回 true。 */
    @Override public boolean isDurationEffectTick(int duration, int amplifier) {
        return true;
    }

    @Override public void applyEffectTick(LivingEntity entity, int amplifier) {
        if (entity.level().isClientSide()) return;
        // 环境火焰：岩浆和火方块每 tick 都会重新点火，这里每 tick 清一次，既不受伤也不带火。
        if (entity.getRemainingFireTicks() > 0) {
            entity.clearFire();
            entity.setSharedFlagOnFire(false);
        }
        // 冻结：退回冻结进度，泡在细雪里也不会走向冻结伤害，高冻结状态会快速恢复。
        int frozen = entity.getTicksFrozen();
        if (frozen > 0) {
            entity.setTicksFrozen(Math.max(0, frozen - AdaptationTuning.FROST_RECOVERY_PER_TICK));
        }
        if (entity instanceof Player player) warnEnding(player);
    }

    /** 剩余约 10 秒时提示一次；剩余时间本身已经在 HUD 上显示，不重复刷屏。 */
    private void warnEnding(Player player) {
        MobEffectInstance self = EnvironmentalAdaptation.instance(player);
        if (self == null || self.getDuration() != AdaptationTuning.ENDING_WARNING_TICKS) return;
        player.displayClientMessage(Component.translatable("message.doraemon_gadgets.environmental_adaptation.ending"), true);
    }
}
