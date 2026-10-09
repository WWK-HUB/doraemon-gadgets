package dev.xiaoye.doraemon.mixin;

import dev.xiaoye.doraemon.momotaro.MomotaroMount;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 桃太郎坐骑座位：按当前碰撞箱高度（含体型）计算，替换 0.75×宽度的通用估算。 */
@Mixin(Entity.class)
public abstract class MomotaroEntityMixin {
    @Inject(method = "isNoGravity", at = @At("HEAD"), cancellable = true)
    private void doraemon$flightGravity(CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof Mob mob && !MomotaroMount.usesNativeRiding(mob) && MomotaroMount.serverRider(mob) != null
                && MomotaroMount.canFly(mob) && !mob.isInWaterOrBubble()) {
            // 仅骑乘时生效，不改实体的 NoGravity NBT，下马后立即恢复原版。
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "positionRider(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity$MoveFunction;)V",
            at = @At("HEAD"), cancellable = true)
    private void doraemon_gadgets$momotaroSeat(Entity passenger, Entity.MoveFunction move, CallbackInfo ci) {
        if (MomotaroMount.positionRider((Entity) (Object) this, passenger, move)) ci.cancel();
    }
}
