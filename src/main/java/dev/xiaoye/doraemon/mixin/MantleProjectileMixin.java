package dev.xiaoye.doraemon.mixin;

import dev.xiaoye.doraemon.hirarimantle.MantleReflection;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Projectile.class)
public abstract class MantleProjectileMixin {
    @Inject(method = "canHitEntity", at = @At("HEAD"), cancellable = true)
    private void doraemon$reflectionGrace(Entity target, CallbackInfoReturnable<Boolean> cir) {
        Projectile shot = (Projectile)(Object)this;
        if (!shot.level().isClientSide && MantleReflection.protectedFrom(shot, target)) cir.setReturnValue(false);
    }
}
