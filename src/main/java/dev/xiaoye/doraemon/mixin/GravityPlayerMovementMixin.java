package dev.xiaoye.doraemon.mixin;

import dev.xiaoye.doraemon.gravitypaint.GravityDirectionUtil;
import dev.xiaoye.doraemon.gravitypaint.GravityManager;
import dev.xiaoye.doraemon.gravitypaint.GravityPlayerPhysics;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Player-level hooks also cover the creative-flight wrapper around LivingEntity.travel. */
@Mixin(Player.class)
public abstract class GravityPlayerMovementMixin {
    @Inject(method = "travel", at = @At("HEAD"), cancellable = true)
    private void doraemon$travel(Vec3 input, CallbackInfo ci) {
        Player player = (Player) (Object) this;
        Vec3 before = player.position();
        if (GravityManager.travel(player, input)) {
            Vec3 moved = player.position().subtract(before);
            player.checkMovementStatistics(moved.x, moved.y, moved.z);
            ci.cancel();
        }
    }

    @Inject(method = "maybeBackOffFromEdge", at = @At("HEAD"), cancellable = true)
    private void doraemon$sneak(Vec3 motion, MoverType type, CallbackInfoReturnable<Vec3> cir) {
        Player player = (Player) (Object) this;
        if (GravityManager.gravityOf(player) != Direction.DOWN)
            cir.setReturnValue(GravityPlayerPhysics.backOffFromEdge(player, motion, type));
    }

    @Inject(method = "drop(Lnet/minecraft/world/item/ItemStack;ZZ)Lnet/minecraft/world/entity/item/ItemEntity;",
            at = @At("RETURN"))
    private void doraemon$toss(ItemStack stack, boolean random, boolean retainOwnership, CallbackInfoReturnable<ItemEntity> cir) {
        Player player = (Player) (Object) this;
        ItemEntity item = cir.getReturnValue();
        if (item == null || GravityManager.gravityOf(player) == Direction.DOWN) return;
        Direction gravity = GravityManager.gravityOf(player);
        Vec3 origin = player.getEyePosition().subtract(GravityDirectionUtil.up(gravity).scale(0.3D));
        item.setPos(origin.x, origin.y, origin.z);
        item.setDeltaMovement(GravityDirectionUtil.toWorld(item.getDeltaMovement(), gravity));
    }
}
