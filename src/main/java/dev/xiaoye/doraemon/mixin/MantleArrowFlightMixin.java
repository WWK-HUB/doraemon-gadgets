package dev.xiaoye.doraemon.mixin;

import dev.xiaoye.doraemon.hirarimantle.MantleReflection;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Finish a reflected impact before vanilla can move down the new, unchecked path this tick. */
@Mixin(AbstractArrow.class)
public abstract class MantleArrowFlightMixin {
    @Unique private int doraemon$beforeMantleImpact;
    @Inject(method = "tick", at = @At(value = "INVOKE", remap = false,
            target = "Lnet/minecraftforge/event/ForgeEventFactory;onProjectileImpactResultNullable(Lnet/minecraft/world/entity/projectile/Projectile;Lnet/minecraft/world/phys/HitResult;)Lnet/minecraftforge/event/entity/ProjectileImpactEvent$ImpactResult;"))
    private void doraemon$beforeReflection(CallbackInfo ci) {
        Projectile shot = (Projectile)(Object)this;
        if (!shot.level().isClientSide) doraemon$beforeMantleImpact = MantleReflection.revision(shot);
    }
    @Inject(method = "tick", cancellable = true, at = @At(value = "INVOKE", shift = At.Shift.AFTER, remap = false,
            target = "Lnet/minecraftforge/event/ForgeEventFactory;onProjectileImpactResultNullable(Lnet/minecraft/world/entity/projectile/Projectile;Lnet/minecraft/world/phys/HitResult;)Lnet/minecraftforge/event/entity/ProjectileImpactEvent$ImpactResult;"))
    private void doraemon$finishReflectedTick(CallbackInfo ci) {
        Projectile shot = (Projectile)(Object)this;
        if (!shot.level().isClientSide && MantleReflection.revision(shot) != doraemon$beforeMantleImpact) ci.cancel();
    }
}
