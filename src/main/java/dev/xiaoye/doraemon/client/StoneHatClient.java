package dev.xiaoye.doraemon.client;

import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.stonehat.StoneHatState;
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
    }
    private StoneHatClient() {}
}
