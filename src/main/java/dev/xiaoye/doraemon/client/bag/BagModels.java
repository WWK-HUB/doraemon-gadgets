package dev.xiaoye.doraemon.client.bag;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.xiaoye.doraemon.DoraemonGadgets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

/** The pouches geometry is shared by the item model and the worn chest layer. */
public final class BagModels {
    public static final ResourceLocation POUCH = ResourceLocation.fromNamespaceAndPath(DoraemonGadgets.MOD_ID, "block/bag_pouch");

    public static void render(PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        var minecraft = Minecraft.getInstance();
        var model = minecraft.getModelManager().getModel(POUCH);
        minecraft.getBlockRenderer().getModelRenderer().renderModel(pose.last(), buffers.getBuffer(RenderType.cutout()),
                null, model, 1, 1, 1, light, overlay);
    }

    private BagModels() {}
}
