package dev.xiaoye.doraemon.mixin;

import dev.xiaoye.doraemon.momotaro.MomotaroMount;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Apply rider input after each mob's native MoveControl and before LivingEntity.travel. */
@Mixin(Mob.class)
public abstract class MomotaroMobControlMixin {
    @Unique private Vec3 doraemon$beforeFlightAi;

    @Inject(method = "serverAiStep", at = @At("HEAD"))
    private void doraemon$rememberFlightMotion(CallbackInfo ci) {
        Mob mob = (Mob) (Object) this;
        doraemon$beforeFlightAi = MomotaroMount.canFly(mob) && ((!MomotaroMount.usesNativeRiding(mob) && MomotaroMount.serverRider(mob) != null)
                || dev.xiaoye.doraemon.momotaro.MomotaroFollowGoal.controlsMovement(mob))
                ? mob.getDeltaMovement() : null;
    }

    @Inject(method = "serverAiStep", at = @At("TAIL"))
    private void doraemon$steerTamedMount(CallbackInfo ci) {
        Mob mob = (Mob) (Object) this;
        Player rider = MomotaroMount.serverRider(mob);
        if (rider != null) {
            // 蝙蝠、幻翼、恶魂等在控制器中另加自主飞行速度，不能累加到骑手输入。
            if (doraemon$beforeFlightAi != null) mob.setDeltaMovement(doraemon$beforeFlightAi);
            MomotaroMount.steer(mob, rider);
        } else dev.xiaoye.doraemon.momotaro.MomotaroFollowGoal.afterControls(mob, doraemon$beforeFlightAi);
        doraemon$beforeFlightAi = null;
    }
}
