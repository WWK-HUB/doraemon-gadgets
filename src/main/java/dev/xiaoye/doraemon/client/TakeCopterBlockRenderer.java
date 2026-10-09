package dev.xiaoye.doraemon.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.xiaoye.doraemon.takecopter.TakeCopterBlock;
import dev.xiaoye.doraemon.takecopter.TakeCopterBlockEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;

public final class TakeCopterBlockRenderer implements BlockEntityRenderer<TakeCopterBlockEntity> {
    public TakeCopterBlockRenderer(BlockEntityRendererProvider.Context context) {}
    @Override public void render(TakeCopterBlockEntity entity, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-entity.getBlockState().getValue(TakeCopterBlock.FACING).toYRot()));
        TakeCopterModels.render(pose, buffers, light, overlay, 0);
        pose.popPose();
    }
}
