package dev.xiaoye.doraemon.mixin;

import dev.xiaoye.doraemon.shockgun.ShockState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.EnderMan;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 休克期间拦截末影人的主动瞬移，不改变它的生命值、仇恨和职业数据。 */
@Mixin(EnderMan.class)
public abstract class ShockEndermanMixin {
    @Inject(method = "teleport()Z", at = @At("HEAD"), cancellable = true)
    private void doraemon$blockShockedTeleport(CallbackInfoReturnable<Boolean> cir) {
        if (ShockState.isShocked((EnderMan) (Object) this)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "teleportTowards(Lnet/minecraft/world/entity/Entity;)Z", at = @At("HEAD"), cancellable = true)
    private void doraemon$blockShockedTeleportTowards(Entity target, CallbackInfoReturnable<Boolean> cir) {
        if (ShockState.isShocked((EnderMan) (Object) this)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "teleport(DDD)Z", at = @At("HEAD"), cancellable = true)
    private void doraemon$blockShockedTeleportTo(double x, double y, double z, CallbackInfoReturnable<Boolean> cir) {
        if (ShockState.isShocked((EnderMan) (Object) this)) {
            cir.setReturnValue(false);
        }
    }
}
