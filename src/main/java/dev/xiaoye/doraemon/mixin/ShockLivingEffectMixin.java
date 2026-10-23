package dev.xiaoye.doraemon.mixin;

import dev.xiaoye.doraemon.registry.GadgetRegistry;
import dev.xiaoye.doraemon.shockgun.ShockState;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Actual removal callback covers expiration, milk and commands, after cancellation checks. */
@Mixin(LivingEntity.class)
public abstract class ShockLivingEffectMixin {
    @Inject(method = "onEffectRemoved", at = @At("HEAD"))
    private void doraemon$shockRecovery(MobEffectInstance effect, CallbackInfo ci) {
        if (effect.getEffect() == GadgetRegistry.SHOCK.get()) {
            ShockState.markImmunity((LivingEntity) (Object) this);
        }
    }
}
