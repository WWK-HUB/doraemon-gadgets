package dev.xiaoye.doraemon.mixin;

import dev.xiaoye.doraemon.momotaro.MomotaroMount;
import dev.xiaoye.doraemon.momotaro.MomotaroTuning;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.monster.Strider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 持钓竿进入原版客户端控制后仍响应 WASD，保留原版加速与熔岩行走。 */
@Mixin({Pig.class, Strider.class})
public abstract class MomotaroSaddleInputMixin {
    @Inject(method = "getRiddenInput", at = @At("HEAD"), cancellable = true)
    private void doraemon$directionalSaddleInput(Player player, Vec3 input, CallbackInfoReturnable<Vec3> cir) {
        if (!MomotaroMount.usesNativeRiding((Entity) (Object) this) && MomotaroMount.rider((Entity) (Object) this) == player) {
            float forward = player.zza < 0 ? player.zza * MomotaroTuning.RIDE_BACKWARD_FACTOR : player.zza;
            cir.setReturnValue(new Vec3(player.xxa * MomotaroTuning.RIDE_STRAFE_FACTOR, 0, forward));
        }
    }
}
