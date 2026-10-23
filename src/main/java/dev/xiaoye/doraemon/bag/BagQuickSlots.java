package dev.xiaoye.doraemon.bag;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import java.util.UUID;

/**
 * Shift + N: takes the bound item out of the bag, or puts the matching held item
 * back. Items only ever move between the bag and the main hand; nothing is copied,
 * dropped or overwritten, and a refused step leaves both sides untouched.
 */
public final class BagQuickSlots {
    public static void use(Player player, int quickSlot) {
        if (quickSlot < 1 || quickSlot > BagTuning.BINDING_COUNT) return;
        if (!player.isAlive() || player.isSpectator() || player.containerMenu != player.inventoryMenu) return;
        UUID bagId = BagLocator.select(player);
        if (bagId == null) return; // no bag carried: the shortcut simply does nothing
        BagHandle handle = BagHandle.open(player, bagId);
        if (handle == null) return;
        int bindingIndex = quickSlot - 1;
        ItemStack template = handle.binding(bindingIndex);
        if (template.isEmpty()) {
            BagService.tell(player, "empty_binding", quickSlot);
            return;
        }
        ItemStack held = player.getMainHandItem();
        // The held item wins: already holding the bound item means "put it back".
        if (!held.isEmpty() && (BagRules.matches(template, held)
                || dev.xiaoye.doraemon.equipment.GadgetDurability.sameAfterUse(template, held))) {
            returnToBag(player, handle, held, bindingIndex);
            return;
        }
        takeFromBag(player, handle, template, held);
    }

    private static void returnToBag(Player player, BagHandle handle, ItemStack held, int bindingIndex) {
        if (!handle.canStore(held)) {
            BagService.tell(player, "no_space");
            return;
        }
        // All-or-nothing: a failed insert leaves the bag and the hand exactly as they were.
        ItemStack updatedBinding = held.copyWithCount(1);
        if (!handle.store(held)) {
            BagService.tell(player, "no_space");
            return;
        }
        handle.bindings().set(bindingIndex, updatedBinding);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        settle(player, handle);
    }

    private static void takeFromBag(Player player, BagHandle handle, ItemStack template, ItemStack held) {
        int index = BagContents.findMatch(handle.storage(), template);
        if (index < 0) {
            BagService.tell(player, "missing");
            return;
        }
        // Remove the bound stack in memory first: its slot is available for the swap.
        // insert is all-or-nothing, and nothing is persisted until settle.
        ItemStack taken = BagContents.take(handle.storage(), index);
        if (!held.isEmpty() && !handle.store(held)) {
            handle.storage().set(index, taken); // insert moved nothing, so this restores the bag
            BagService.tell(player, "no_space");
            return;
        }
        player.setItemInHand(InteractionHand.MAIN_HAND, taken);
        settle(player, handle);
    }

    private static void settle(Player player, BagHandle handle) {
        handle.flush();
        BagService.refreshMenu(player, handle.id());
        player.inventoryMenu.broadcastChanges();
    }

    private BagQuickSlots() {}
}
