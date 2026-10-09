package dev.xiaoye.doraemon.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.xiaoye.doraemon.takecopter.FlightTuning;
import dev.xiaoye.doraemon.takecopter.TakeCopterData;
import dev.xiaoye.doraemon.stonehat.StoneHatState;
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
        if (!TakeCopterData.isEquipped(entity) || entity.isInvisible()) return;
        pose.pushPose();
        getParentModel().getHead().translateAndRotate(pose);
        boolean helmet = TakeCopterData.isHelmet(entity.getItemBySlot(EquipmentSlot.HEAD));
        // Head top is y=-8/16; vanilla helmets have a one-pixel outer dilation.
        // 石头帽的新圆顶比原版头盔高，竹蜻蜓底座需落在圆顶上方。
        boolean hat = StoneHatState.isInstalled(entity.getItemBySlot(EquipmentSlot.HEAD))
                || entity.getItemBySlot(EquipmentSlot.HEAD).is(dev.xiaoye.doraemon.registry.GadgetRegistry.STONE_HAT.get());
        pose.translate(0, hat ? -0.8015F : helmet ? -0.5675F : -0.505F, 0);
        float scale = FlightTuning.HEAD_MODEL_SCALE;
        pose.scale(scale, -scale, -scale);
        float angle = TakeCopterClient.isPowered(entity) ? (entity.tickCount + partialTick) * FlightTuning.ROTOR_RADIANS_PER_TICK : 0;
        TakeCopterModels.render(pose, buffers, light, OverlayTexture.NO_OVERLAY, angle);
        pose.popPose();
    }
}
