package dev.xiaoye.doraemon.client;

import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.bag.BagData;
import dev.xiaoye.doraemon.bag.BagLocator;
import dev.xiaoye.doraemon.network.BagNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

/**
 * Client-side bag gestures: Shift + a top-row number asks the server for a quick slot,
 * and the survival inventory grows an entry for the worn bag.
 */
@Mod.EventBusSubscriber(modid = DoraemonGadgets.MOD_ID, value = Dist.CLIENT)
public final class BagClient {
    public static final net.minecraft.client.KeyMapping OPEN_BAG = new net.minecraft.client.KeyMapping(
            "key.doraemon_gadgets.open_bag", net.minecraftforge.client.settings.KeyConflictContext.IN_GAME,
            net.minecraftforge.client.settings.KeyModifier.ALT, com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_B, "key.categories.doraemon_gadgets");
    private static final int TOP_ROW_FIRST = GLFW.GLFW_KEY_1;
    private static final int TOP_ROW_LAST = GLFW.GLFW_KEY_9;
    private static final int INVENTORY_WIDTH = 176;
    private static final int INVENTORY_HEIGHT = 166;
    private static final int ENTRY_WIDTH = 64;
    private static final int ENTRY_HEIGHT = 20;
    private static final int ENTRY_GAP = 2;

    @SubscribeEvent public static void tick(net.minecraftforge.event.TickEvent.ClientTickEvent event) {
        if (event.phase != net.minecraftforge.event.TickEvent.Phase.END) return;
        Minecraft minecraft = Minecraft.getInstance();
        boolean clicked = false;
        while (OPEN_BAG.consumeClick()) clicked = true;
        if (clicked && minecraft.player != null && minecraft.level != null && minecraft.screen == null
                && minecraft.isWindowActive()) BagNetwork.openCarriedBag();
    }

    @SubscribeEvent public static void key(InputEvent.Key event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (event.getAction() != GLFW.GLFW_PRESS || minecraft.player == null || minecraft.level == null) return;
        if (minecraft.screen != null || !minecraft.isWindowActive()) return;
        if (!carriesBag(minecraft.player)) return;
        if ((event.getModifiers() & GLFW.GLFW_MOD_SHIFT) == 0) return;
        int key = event.getKey();
        if (key < TOP_ROW_FIRST || key > TOP_ROW_LAST) return; // Numpad and every other key are ignored
        int index = key - TOP_ROW_FIRST;
        // Consume the click the vanilla hotbar swap would read: plain 1..9 keeps
        // switching slots, Shift + 1..9 never does.
        if (index < minecraft.options.keyHotbarSlots.length) {
            minecraft.options.keyHotbarSlots[index].consumeClick();
        }
        BagNetwork.quickSlot(index + 1);
    }

    @SubscribeEvent public static void screen(ScreenEvent.Init.Post event) {
        if (!(event.getScreen() instanceof InventoryScreen screen)) return;
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || !wornBag(minecraft.player)) return;
        int left = (screen.width - INVENTORY_WIDTH) / 2;
        int top = (screen.height - INVENTORY_HEIGHT) / 2;
        event.addListener(Button.builder(Component.translatable("gui.doraemon_gadgets.bag.entry"), button -> BagNetwork.openWornBag())
                .bounds(left, top - ENTRY_HEIGHT - ENTRY_GAP, ENTRY_WIDTH, ENTRY_HEIGHT).build());
    }

    private static boolean wornBag(Player player) {
        return BagLocator.isWorn(player);
    }

    private static boolean carriesBag(Player player) {
        if (wornBag(player) || BagData.isBag(player.getOffhandItem()) || BagData.hasInstalledBag(player.getOffhandItem())) return true;
        for (ItemStack stack : player.getInventory().items)
            if (BagData.isBag(stack) || BagData.hasInstalledBag(stack)) return true;
        return false;
    }

    @SubscribeEvent public static void tooltip(ItemTooltipEvent event) {
        if (BagData.hasInstalledBag(event.getItemStack())) {
            event.getToolTip().add(Component.translatable("tooltip.doraemon_gadgets.bag_installed"));
        }
    }

    private BagClient() {}
}
