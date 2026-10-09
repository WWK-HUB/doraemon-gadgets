package dev.xiaoye.doraemon.mixin;

import dev.xiaoye.doraemon.momotaro.MomotaroMount;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.AbstractGolem;
import net.minecraft.world.entity.monster.Shulker;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 骑乘期间允许连续移动，下马后恢复吸附、闭壳和受伤瞬移等原版行为。 */
@Mixin(Shulker.class)
public abstract class MomotaroShulkerMixin extends AbstractGolem {
    protected MomotaroShulkerMixin(EntityType<? extends AbstractGolem> type, Level level) {
        super(type, level);
    }

    @Inject(method = "getDeltaMovement", at = @At("HEAD"), cancellable = true)
    private void doraemon$readRiddenMotion(CallbackInfoReturnable<Vec3> cir) {
        if (!MomotaroMount.usesNativeRiding(this) && MomotaroMount.rider(this) != null) cir.setReturnValue(super.getDeltaMovement());
    }

    @Inject(method = "setDeltaMovement(Lnet/minecraft/world/phys/Vec3;)V", at = @At("HEAD"), cancellable = true)
    private void doraemon$writeRiddenMotion(Vec3 motion, CallbackInfo ci) {
        if (!MomotaroMount.usesNativeRiding(this) && MomotaroMount.rider(this) != null) {
            super.setDeltaMovement(motion);
            ci.cancel();
        }
    }

    @Inject(method = "setPos", at = @At("HEAD"), cancellable = true)
    private void doraemon$continuousRiddenPosition(double x, double y, double z, CallbackInfo ci) {
        if (!MomotaroMount.usesNativeRiding(this) && MomotaroMount.rider(this) != null) {
            super.setPos(x, y, z);
            ci.cancel();
        }
    }

    @Inject(method = "findNewAttachment", at = @At("HEAD"), cancellable = true)
    private void doraemon$deferAttachmentWhileRidden(CallbackInfo ci) {
        if (!MomotaroMount.usesNativeRiding(this) && MomotaroMount.serverRider(this) != null) ci.cancel();
    }
}
