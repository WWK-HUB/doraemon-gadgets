package dev.xiaoye.doraemon.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.xiaoye.doraemon.DoraemonGadgets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

/** Same two baked meshes/texture for placed blocks, players and armor stands. */
public final class TakeCopterModels {
    public static final ResourceLocation BASE = ResourceLocation.fromNamespaceAndPath(DoraemonGadgets.MOD_ID, "block/take_copter_base");
    public static final ResourceLocation ROTOR = ResourceLocation.fromNamespaceAndPath(DoraemonGadgets.MOD_ID, "block/take_copter_rotor");

    public static void render(PoseStack pose, MultiBufferSource buffers, int light, int overlay, float angle) {
        pose.pushPose();
        pose.translate(-0.5, 0, -0.5);
        part(BASE, pose, buffers, light, overlay);
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotation(angle));
        pose.translate(-0.5, 0, -0.5);
        part(ROTOR, pose, buffers, light, overlay);
        pose.popPose();
    }
    private static void part(ResourceLocation id, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        var mc = Minecraft.getInstance();
        var model = mc.getModelManager().getModel(id);
        mc.getBlockRenderer().getModelRenderer().renderModel(pose.last(), buffers.getBuffer(RenderType.cutout()),
                null, model, 1, 1, 1, light, overlay);
    }
    private TakeCopterModels() {}
}
