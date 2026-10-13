package dev.xiaoye.doraemon.mixin;

import dev.xiaoye.doraemon.momotaro.MomotaroFollowGoal;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.level.pathfinder.Path;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PathNavigation.class)
public abstract class MomotaroNavigationMixin {
    @Shadow @Final protected Mob mob;
    @Shadow protected float maxDistanceToWaypoint;
    @Shadow protected Path path;

    // Intermediate nodes need vanilla wide-body tolerance; only the destination needs precision.
    @Inject(method = "followThePath", at = @At(value = "FIELD",
            target = "Lnet/minecraft/world/entity/ai/navigation/PathNavigation;maxDistanceToWaypoint:F",
            opcode = 181, shift = At.Shift.AFTER))
    private void doraemon$followNodeTolerance(CallbackInfo ci) {
        if (path != null && path.getNextNodeIndex() == path.getNodeCount() - 1 && MomotaroFollowGoal.controlsMovement(mob))
            maxDistanceToWaypoint = Math.min(maxDistanceToWaypoint, 0.6F);
    }
}
