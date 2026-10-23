package dev.xiaoye.doraemon.mixin;

import dev.xiaoye.doraemon.shockgun.ShockState;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 休克期间禁止主动跳跃；服务端和客户端表现一致。 */
@Mixin(LivingEntity.class)
public abstract class ShockLivingJumpMixin {
    @Inject(method = "jumpFromGround", at = @At("HEAD"), cancellable = true)
    private void doraemon$blockShockedJump(CallbackInfo ci) {
        LivingEntity entity = (LivingEntity) (Object) this;
        if (ShockState.isShocked(entity)) {
            ci.cancel();
        }
    }
}
