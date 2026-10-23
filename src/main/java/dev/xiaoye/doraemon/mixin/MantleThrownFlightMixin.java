package dev.xiaoye.doraemon.mixin;

import dev.xiaoye.doraemon.hirarimantle.MantleReflection;
import net.minecraft.world.entity.projectile.AbstractHurtingProjectile;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.entity.projectile.Projectile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Fireballs and bottles also need a fresh swept collision after changing direction. */
@Mixin({AbstractHurtingProjectile.class, ThrowableProjectile.class})
public abstract class MantleThrownFlightMixin {
    @Unique private int doraemon$beforeMantleImpact;
    @Inject(method = "tick", at = @At(value = "INVOKE", remap = false,
            target = "Lnet/minecraftforge/event/ForgeEventFactory;onProjectileImpact(Lnet/minecraft/world/entity/projectile/Projectile;Lnet/minecraft/world/phys/HitResult;)Z"))
    private void doraemon$beforeReflection(CallbackInfo ci) {
        Projectile shot = (Projectile)(Object)this;
        if (!shot.level().isClientSide) doraemon$beforeMantleImpact = MantleReflection.revision(shot);
    }
    @Inject(method = "tick", cancellable = true, at = @At(value = "INVOKE", shift = At.Shift.AFTER, remap = false,
            target = "Lnet/minecraftforge/event/ForgeEventFactory;onProjectileImpact(Lnet/minecraft/world/entity/projectile/Projectile;Lnet/minecraft/world/phys/HitResult;)Z"))
    private void doraemon$finishReflectedTick(CallbackInfo ci) {
        Projectile shot = (Projectile)(Object)this;
        if (!shot.level().isClientSide && MantleReflection.revision(shot) != doraemon$beforeMantleImpact) ci.cancel();
    }
}
