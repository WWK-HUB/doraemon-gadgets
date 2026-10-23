package dev.xiaoye.doraemon.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.xiaoye.doraemon.registry.GadgetRegistry;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.decoration.ArmorStand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** These renderers already have the dedicated StoneHatHeadLayer. */
@Mixin(HumanoidArmorLayer.class)
public abstract class StoneHatArmorLayerMixin {
    @Inject(method = "renderArmorPiece", at = @At("HEAD"), cancellable = true)
    private void doraemon$keepStoneHatModel(PoseStack pose, MultiBufferSource buffers, LivingEntity entity,
            EquipmentSlot slot, int light, HumanoidModel<?> model, CallbackInfo ci) {
        if (slot == EquipmentSlot.HEAD && (entity instanceof Player || entity instanceof ArmorStand)
                && entity.getItemBySlot(slot).is(GadgetRegistry.STONE_HAT.get())) ci.cancel();
    }
}
