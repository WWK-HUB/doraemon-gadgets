package dev.xiaoye.doraemon.mixin;

import dev.xiaoye.doraemon.momotaro.MomotaroMount;
import dev.xiaoye.doraemon.momotaro.MomotaroFollowGoal;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 桃太郎坐骑座位：按当前碰撞箱高度（含体型）计算，替换 0.75×宽度的通用估算。 */
@Mixin(Entity.class)
public abstract class MomotaroEntityMixin {
    @ModifyVariable(method = "move", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private Vec3 doraemon$followDisplacement(Vec3 movement, MoverType type, Vec3 original) {
        if (type != MoverType.SELF || !((Object) this instanceof Mob mob) || mob.hurtTime > 0
                || !MomotaroFollowGoal.controlsMovement(mob)) return movement;
        double horizontal = movement.horizontalDistance();
        double factor = horizontal > MomotaroFollowGoal.MAX_SPEED ? MomotaroFollowGoal.MAX_SPEED / horizontal : 1;
        double y = MomotaroMount.canFly(mob) ? Math.max(-MomotaroFollowGoal.MAX_SPEED, Math.min(MomotaroFollowGoal.MAX_SPEED, movement.y)) : movement.y;
        return new Vec3(movement.x * factor, y, movement.z * factor);
    }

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
