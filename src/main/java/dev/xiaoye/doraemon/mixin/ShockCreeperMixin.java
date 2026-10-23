package dev.xiaoye.doraemon.mixin;

import dev.xiaoye.doraemon.shockgun.ShockState;
import net.minecraft.world.entity.monster.Creeper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 休克期间拦截苦力怕引爆：即使引信在命中前一 tick 恰好走完，也不会在昏迷中爆炸。
 * 不删除、不重建实体，苏醒后按原版规则重新计时。
 */
@Mixin(Creeper.class)
public abstract class ShockCreeperMixin {
    @Inject(method = "explodeCreeper", at = @At("HEAD"), cancellable = true)
    private void doraemon$cancelShockedExplosion(CallbackInfo ci) {
        if (ShockState.isShocked((Creeper) (Object) this)) {
            ci.cancel();
        }
    }
}
