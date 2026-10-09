package dev.xiaoye.doraemon.client.orchestra;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.orchestra.OrchestraEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

public final class OrchestraRenderer extends MobRenderer<OrchestraEntity, OrchestraModel> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(DoraemonGadgets.MOD_ID, "textures/entity/orchestra.png");
    public OrchestraRenderer(EntityRendererProvider.Context context) { super(context, new OrchestraModel(context.bakeLayer(OrchestraModel.LAYER)), .35f); }
    @Override public ResourceLocation getTextureLocation(OrchestraEntity entity) { return TEXTURE; }
    @Override protected boolean shouldShowName(OrchestraEntity entity) { return true; }
    @Override protected void renderNameTag(OrchestraEntity entity, Component name, PoseStack pose,
                                           MultiBufferSource buffer, int light) {
        String key = !entity.isPerforming() ? "idle" : entity.isFollowing() ? "following" : "stationary";
        ChatFormatting color = !entity.isPerforming() ? ChatFormatting.GRAY
                : entity.isFollowing() ? ChatFormatting.GREEN : ChatFormatting.GOLD;
        super.renderNameTag(entity, Component.translatable("status.doraemon_gadgets.orchestra." + key)
                .withStyle(color), pose, buffer, light);
    }
}
