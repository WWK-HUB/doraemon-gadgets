package dev.xiaoye.doraemon.mixin;

import dev.xiaoye.doraemon.gravitypaint.GravityManager;
import dev.xiaoye.doraemon.gravitypaint.GravityPlayerPhysics;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 玩家起跳使用主观上方；倾斜时落距由 GravityManager 在服务端统一结算。 */
@Mixin(LivingEntity.class)
public abstract class GravityTravelMixin {
    @Inject(method = "checkFallDamage", at = @At("HEAD"), cancellable = true)
    private void doraemon$fall(double y, boolean grounded, BlockState block, BlockPos pos, CallbackInfo ci) {
        if ((Object) this instanceof Player player && GravityManager.gravityOf(player) != Direction.DOWN) {
            player.resetFallDistance();
            ci.cancel();
        }
    }

    @Inject(method = "jumpFromGround", at = @At("HEAD"), cancellable = true)
    private void doraemon$gravityJump(CallbackInfo ci) {
        if (GravityPlayerPhysics.jump((LivingEntity) (Object) this)) ci.cancel();
    }
}
