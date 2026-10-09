package dev.xiaoye.doraemon.mixin;

import dev.xiaoye.doraemon.gravitypaint.GravityPaintEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LevelChunk.class)
public abstract class GravityPaintBlockMixin {
    @Inject(method = "setBlockState", at = @At("RETURN"))
    private void doraemon$clearReplacedPaint(BlockPos pos, BlockState state, boolean moving,
                                           CallbackInfoReturnable<BlockState> cir) {
        if (((LevelChunk) (Object) this).getLevel() instanceof ServerLevel level)
            GravityPaintEvents.blockReplaced(level, pos, cir.getReturnValue(), state);
        else if (cir.getReturnValue() != null)
            dev.xiaoye.doraemon.gravitypaint.GravityPaintCache.invalidate(pos);
    }
}
