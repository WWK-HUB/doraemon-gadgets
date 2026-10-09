package dev.xiaoye.doraemon.client.bag;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.xiaoye.doraemon.bag.BagData;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/**
 * Draws the pouch over the chest whenever the chest slot is a bag or a chestplate
 * that carries one; the vanilla armour layer stays untouched underneath.
 */
public final class BagWornLayer<T extends LivingEntity, M extends HumanoidModel<T>> extends RenderLayer<T, M> {
    // The entity model frame has +y down and -z forward, so the pouch is placed in the
    // chest area and the model is mirrored before it is drawn.
    private static final float MODEL_CENTER = 0.5F;
    private static final float CHEST_DEPTH = 0.906F;
    private static final float CHEST_FRONT = 0.327F;

    public BagWornLayer(RenderLayerParent<T, M> parent) { super(parent); }

    public static boolean wearsBag(LivingEntity entity) {
        ItemStack chest = entity.getItemBySlot(EquipmentSlot.CHEST);
        return BagData.isBag(chest) || BagData.hasInstalledBag(chest);
    }

    @Override public void render(PoseStack pose, MultiBufferSource buffers, int light, T entity,
            float limbSwing, float limbAmount, float partialTick, float age, float headYaw, float headPitch) {
        if (entity.isInvisible() || !wearsBag(entity)) return;
        pose.pushPose();
        getParentModel().body.translateAndRotate(pose);
        pose.translate(-MODEL_CENTER, CHEST_DEPTH, CHEST_FRONT);
        pose.scale(1, -1, -1);
        BagModels.render(pose, buffers, light, OverlayTexture.NO_OVERLAY);
        pose.popPose();
    }
}
