package dev.xiaoye.doraemon.mixin;

import dev.xiaoye.doraemon.gravitypaint.GravityManager;
import dev.xiaoye.doraemon.gravitypaint.GravityPlayerGeometry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import org.apache.commons.lang3.tuple.Pair;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ScreenEffectRenderer.class)
public abstract class GravityScreenEffectMixin {
    // Forge-added method has no Mojang/SRG name mapping.
    @Inject(method = "getOverlayBlock", at = @At("HEAD"), cancellable = true, remap = false)
    private static void doraemon$actualEye(Player player, CallbackInfoReturnable<Pair<BlockState, BlockPos>> cir) {
        if (GravityManager.gravityOf(player) == Direction.DOWN) return;
        var camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        BlockPos pos = GravityPlayerGeometry.viewBlockingBlock(player,
                camera.getEntity() == player ? camera.getPosition() : player.getEyePosition());
        cir.setReturnValue(pos == null ? null : Pair.of(player.level().getBlockState(pos), pos));
    }
}
