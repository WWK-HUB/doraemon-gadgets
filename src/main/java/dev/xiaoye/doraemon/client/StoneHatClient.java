package dev.xiaoye.doraemon.client;

import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.stonehat.StoneHatState;
import dev.xiaoye.doraemon.equipment.HeadAttachments;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = DoraemonGadgets.MOD_ID, value = Dist.CLIENT)
public final class StoneHatClient {
    @SubscribeEvent public static void tooltip(ItemTooltipEvent event) {
        if (StoneHatState.isInstalled(event.getItemStack()))
            event.getToolTip().add(Component.translatable("tooltip.doraemon_gadgets.stone_hat_installed"));
        var stack = event.getItemStack();
        for (var type : HeadAttachments.Type.values()) {
            var attachment = HeadAttachments.get(stack, type);
            if (!attachment.isEmpty()) event.getToolTip().add(Component.translatable("tooltip.doraemon_gadgets.attachment_durability",
                    attachment.getHoverName(), attachment.getMaxDamage() - attachment.getDamageValue(), attachment.getMaxDamage()));
        }
        if (HeadAttachments.isHeadEquipment(stack)) {
            event.getToolTip().add(Component.translatable(HeadAttachments.canModify(stack)
                    ? "tooltip.doraemon_gadgets.head_attachments"
                    : "tooltip.doraemon_gadgets.head_attachments_unavailable"));
        } else if (event.getEntity() != null && stack.canEquip(EquipmentSlot.HEAD, event.getEntity())
                && HeadAttachments.Type.of(stack) == null) {
            event.getToolTip().add(Component.translatable("tooltip.doraemon_gadgets.head_attachments_nonstandard"));
        }
    }
    private StoneHatClient() {}
}
