package dev.xiaoye.doraemon.mixin;

import dev.xiaoye.doraemon.gravitypaint.GravityManager;
import dev.xiaoye.doraemon.gravitypaint.GravityDirectionUtil;
import dev.xiaoye.doraemon.gravitypaint.GravityPlayerGeometry;
import dev.xiaoye.doraemon.gravitypaint.GravityPlayerPhysics;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 原版实体位置保留为脚点，玩家朝向墙面或天花板时按主观上方构造碰撞箱和眼睛位置。 */
@Mixin(Entity.class)
public abstract class GravityPlayerGeometryMixin {
    @Unique private Vec3 doraemon$gravityMoveStart;

    @Inject(method = "getBoundingBoxForPose", at = @At("HEAD"), cancellable = true)
    private void doraemon$poseBox(Pose pose, CallbackInfoReturnable<AABB> cir) {
        if ((Object) this instanceof Player player && GravityManager.gravityOf(player) != net.minecraft.core.Direction.DOWN)
            cir.setReturnValue(GravityPlayerGeometry.poseBox(player, pose, GravityManager.gravityOf(player)));
    }

    @Inject(method = "collide", at = @At("HEAD"), cancellable = true)
    private void doraemon$step(Vec3 motion, CallbackInfoReturnable<Vec3> cir) {
        if ((Object) this instanceof Player player) {
            var state = GravityManager.peek(player);
            if (state != null && (state.tilted() || (state.locked()
                    && GravityManager.paintedStepHeight(player, motion, player.getStepHeight()) > player.getStepHeight())))
                cir.setReturnValue(GravityPlayerPhysics.collide(player, motion));
        }
    }

    @Inject(method = "move", at = @At("HEAD"))
    private void doraemon$beforeMove(MoverType type, Vec3 motion, CallbackInfo ci) {
        doraemon$gravityMoveStart = (Object) this instanceof Player player ? player.position() : null;
    }

    @Inject(method = "move", at = @At("RETURN"))
    private void doraemon$afterMove(MoverType type, Vec3 motion, CallbackInfo ci) {
        if ((Object) this instanceof Player player && doraemon$gravityMoveStart != null)
            GravityPlayerPhysics.afterMove(player, doraemon$gravityMoveStart, motion);
    }
    @Inject(method = "makeBoundingBox", at = @At("HEAD"), cancellable = true)
    private void doraemon$orientedBox(CallbackInfoReturnable<AABB> cir) {
        if (!((Object) this instanceof Player player)) return;
        var state = GravityManager.peek(player);
        if (state != null && state.tilted())
            cir.setReturnValue(GravityPlayerGeometry.box(player, player.position(), state.gravity()));
    }

    @Inject(method = "getEyePosition(F)Lnet/minecraft/world/phys/Vec3;", at = @At("HEAD"), cancellable = true)
    private void doraemon$orientedEye(float partialTick, CallbackInfoReturnable<Vec3> cir) {
        if (!((Object) this instanceof Player player)) return;
        var state = GravityManager.peek(player);
        if (state == null || !state.tilted()) return;
        Vec3 feet = new Vec3(player.xo + (player.getX() - player.xo) * partialTick,
                player.yo + (player.getY() - player.yo) * partialTick,
                player.zo + (player.getZ() - player.zo) * partialTick);
        cir.setReturnValue(feet.add(state.up().scale(player.getEyeHeight())));
    }

    @Inject(method = "getEyePosition()Lnet/minecraft/world/phys/Vec3;", at = @At("HEAD"), cancellable = true)
    private void doraemon$orientedEyeNow(CallbackInfoReturnable<Vec3> cir) {
        if (!((Object) this instanceof Player player)) return;
        var state = GravityManager.peek(player);
        if (state != null && state.tilted())
            cir.setReturnValue(player.position().add(state.up().scale(player.getEyeHeight())));
    }

    @Inject(method = "getViewVector", at = @At("HEAD"), cancellable = true)
    private void doraemon$orientedView(float partialTick, CallbackInfoReturnable<Vec3> cir) {
        if (!((Object) this instanceof Player player)) return;
        var state = GravityManager.peek(player);
        if (state == null || !state.tilted()) return;
        Vec3 ordinary = Vec3.directionFromRotation(player.getViewXRot(partialTick), player.getViewYRot(partialTick));
        cir.setReturnValue(GravityDirectionUtil.toWorld(ordinary, state.gravity()));
    }

    @Inject(method = "getLookAngle", at = @At("HEAD"), cancellable = true)
    private void doraemon$orientedLook(CallbackInfoReturnable<Vec3> cir) {
        if (!((Object) this instanceof Player player)) return;
        var state = GravityManager.peek(player);
        if (state == null || !state.tilted()) return;
        Vec3 ordinary = Vec3.directionFromRotation(player.getXRot(), player.getYRot());
        cir.setReturnValue(GravityDirectionUtil.toWorld(ordinary, state.gravity()));
    }

    @Inject(method = "getEyeY", at = @At("HEAD"), cancellable = true)
    private void doraemon$orientedEyeY(CallbackInfoReturnable<Double> cir) {
        if (!((Object) this instanceof Player player)) return;
        var state = GravityManager.peek(player);
        if (state != null && state.tilted())
            cir.setReturnValue(player.position().add(state.up().scale(player.getEyeHeight())).y);
    }
}
