package dev.xiaoye.doraemon.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.xiaoye.doraemon.client.gravitypaint.GravityPaintClient;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemEntityRenderer;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 掉落物姿态：贴在油漆面上的物品按主观方向摆放，阴影也随之落在同一个面上。 */
@Mixin(ItemEntityRenderer.class)
public abstract class GravityItemRendererMixin {
    @Inject(method = "render", at = @At("HEAD"))
    private void doraemon$gravityPose(ItemEntity item, float yaw, float partialTick, PoseStack pose,
                                      MultiBufferSource buffers, int light, CallbackInfo ci) {
        GravityPaintClient.rotateItemPose(item, pose);
    }
}
