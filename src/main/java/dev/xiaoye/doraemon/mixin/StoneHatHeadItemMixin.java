package dev.xiaoye.doraemon.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.xiaoye.doraemon.registry.GadgetRegistry;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.CustomHeadLayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The dedicated StoneHatHeadLayer renders the hat instead of the generic head-slot item sprite. */
@Mixin(CustomHeadLayer.class)
public abstract class StoneHatHeadItemMixin {
    @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V",
            at = @At("HEAD"), cancellable = true)
    private void doraemon$skipStoneHatSprite(PoseStack pose, MultiBufferSource buffers, int light,
            LivingEntity entity, float limbSwing, float limbAmount, float partialTick,
            float age, float headYaw, float headPitch, CallbackInfo ci) {
        if ((entity instanceof Player || entity instanceof ArmorStand)
                && entity.getItemBySlot(EquipmentSlot.HEAD).is(GadgetRegistry.STONE_HAT.get())) {
            ci.cancel();
        }
    }
}
