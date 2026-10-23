package dev.xiaoye.doraemon.mixin;

import dev.xiaoye.doraemon.shockgun.ShockState;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 休克期间跳过 {@link Mob#serverAiStep()}：寻路、目标选择、感知、Brain 和自定义 AI 一起暂停，
 * 但重力、流体、碰撞、乘客关系仍然由 {@code LivingEntity#aiStep()} 正常处理。
 * 效果到期后自动恢复，不需要写回任何 AI / 驯服 / 职业数据。
 */
@Mixin(Mob.class)
public abstract class ShockMobAiMixin {
    @Inject(method = "serverAiStep", at = @At("HEAD"), cancellable = true)
    private void doraemon$pauseShockedAi(CallbackInfo ci) {
        Mob mob = (Mob) (Object) this;
        if (!mob.level().isClientSide && ShockState.isShocked(mob)) {
            ShockState.stopActions(mob);
            ci.cancel();
        }
    }
}
