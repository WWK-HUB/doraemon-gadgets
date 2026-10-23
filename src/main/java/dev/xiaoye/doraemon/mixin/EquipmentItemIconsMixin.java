package dev.xiaoye.doraemon.mixin;

import dev.xiaoye.doraemon.bag.BagData;
import dev.xiaoye.doraemon.equipment.HeadAttachments;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Add badges only, before vanilla bars/counts; never replace another mod's item model. */
@Mixin(GuiGraphics.class)
public abstract class EquipmentItemIconsMixin {
    @Inject(method = "renderItemDecorations(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;IILjava/lang/String;)V", at = @At("HEAD"))
    private void doraemon$attachments(Font font, ItemStack stack, int x, int y, String text, CallbackInfo ci) {
        var g = (GuiGraphics)(Object)this;
        int offset = 0;
        for (var type : HeadAttachments.Type.values()) {
            ItemStack attachment = HeadAttachments.get(stack, type);
            if (!attachment.isEmpty()) { doraemon$badge(g, attachment, x + offset, y); offset += 8; }
        }
        if (BagData.hasInstalledBag(stack) && BagData.canModify(stack)) doraemon$badge(g, BagData.installedBag(stack), x + 8, y);
    }
    private static void doraemon$badge(GuiGraphics g, ItemStack stack, int x, int y) {
        g.pose().pushPose();
        g.pose().translate(x, y, 200); g.pose().scale(.5F, .5F, 1);
        g.renderItem(stack, 0, 0);
        g.pose().popPose();
    }
}
