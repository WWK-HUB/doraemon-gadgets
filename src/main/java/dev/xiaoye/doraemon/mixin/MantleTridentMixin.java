package dev.xiaoye.doraemon.mixin;

import dev.xiaoye.doraemon.hirarimantle.MantleReflection;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Damage uses the reflector, while Loyalty and eventual pickup retain the original thrower's ownership. */
@Mixin(ThrownTrident.class)
public abstract class MantleTridentMixin extends AbstractArrow {
    @Shadow private boolean dealtDamage;
    protected MantleTridentMixin(EntityType<? extends AbstractArrow> type, Level level) { super(type, level); }
    @Inject(method = "tick", at = @At("HEAD"))
    private void doraemon$returnOwner(CallbackInfo ci) {
        if (dealtDamage || inGroundTime > 4 || isNoPhysics()) MantleReflection.restoreTridentOwner((ThrownTrident)(Object)this);
    }
    @Inject(method = "onHitEntity", at = @At("RETURN"))
    private void doraemon$afterHit(EntityHitResult hit, CallbackInfo ci) {
        MantleReflection.restoreTridentOwner((ThrownTrident)(Object)this);
    }
}
