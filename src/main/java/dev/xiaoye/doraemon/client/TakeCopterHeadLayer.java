package dev.xiaoye.doraemon.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.xiaoye.doraemon.takecopter.FlightTuning;
import dev.xiaoye.doraemon.takecopter.TakeCopterData;
import dev.xiaoye.doraemon.equipment.GadgetEquipment;
import dev.xiaoye.doraemon.equipment.HeadAttachments;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HeadedModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;

public final class TakeCopterHeadLayer<T extends LivingEntity, M extends EntityModel<T> & HeadedModel> extends RenderLayer<T, M> {
    public TakeCopterHeadLayer(RenderLayerParent<T, M> parent) { super(parent); }
    @Override public void render(PoseStack pose, MultiBufferSource buffers, int light, T entity,
            float limbSwing, float limbAmount, float partialTick, float age, float headYaw, float headPitch) {
        var equipped = GadgetEquipment.head(entity, HeadAttachments.Type.TAKE_COPTER);
        if (equipped == null || !equipped.visible() || entity.isInvisible()) return;
        pose.pushPose();
        getParentModel().getHead().translateAndRotate(pose);
        boolean helmet = TakeCopterData.isHelmet(entity.getItemBySlot(EquipmentSlot.HEAD));
        // Head top is y=-8/16; vanilla helmets have a one-pixel outer dilation.
        // 石头帽的新圆顶比原版头盔高，竹蜻蜓底座需落在圆顶上方。
        var stoneHat = GadgetEquipment.head(entity, HeadAttachments.Type.STONE_HAT);
        boolean hat = stoneHat != null && stoneHat.visible();
        pose.translate(0, hat ? -0.8015F : helmet ? -0.5675F : -0.505F, 0);
        float scale = FlightTuning.HEAD_MODEL_SCALE;
        pose.scale(scale, -scale, -scale);
        float angle = TakeCopterClient.isPowered(entity) ? (entity.tickCount + partialTick) * FlightTuning.ROTOR_RADIANS_PER_TICK : 0;
        TakeCopterModels.render(pose, buffers, light, OverlayTexture.NO_OVERLAY, angle);
        pose.popPose();
    }
}
