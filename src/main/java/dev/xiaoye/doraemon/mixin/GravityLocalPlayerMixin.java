package dev.xiaoye.doraemon.mixin;

import dev.xiaoye.doraemon.gravitypaint.GravityDirectionUtil;
import dev.xiaoye.doraemon.gravitypaint.GravityManager;
import dev.xiaoye.doraemon.gravitypaint.GravityPlayerPhysics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LocalPlayer.class)
public abstract class GravityLocalPlayerMixin {
    @Inject(method = "moveTowardsClosestSpace", at = @At("HEAD"), cancellable = true)
    private void doraemon$skipUprightSamples(double x, double z, CallbackInfo ci) {
        if (GravityManager.gravityOf((LocalPlayer) (Object) this) != Direction.DOWN) ci.cancel();
    }

    @Inject(method = "aiStep", at = @At("HEAD"))
    private void doraemon$pushActualBody(CallbackInfo ci) {
        LocalPlayer player = (LocalPlayer) (Object) this;
        if (!player.noPhysics && GravityManager.gravityOf(player) != Direction.DOWN) GravityPlayerPhysics.pushOut(player);
    }

    // This is the single Vec3.add(DDD) in aiStep: creative flight's space/shift acceleration.
    @Redirect(method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/Vec3;add(DDD)Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 doraemon$flightInput(Vec3 velocity, double x, double y, double z) {
        LocalPlayer player = (LocalPlayer) (Object) this;
        Direction gravity = GravityManager.gravityOf(player);
        return player.getAbilities().flying && gravity != Direction.DOWN
                ? velocity.add(GravityDirectionUtil.toWorld(new Vec3(x, y, z), gravity)) : velocity.add(x, y, z);
    }
}
