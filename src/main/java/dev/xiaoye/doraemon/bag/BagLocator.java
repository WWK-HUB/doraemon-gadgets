package dev.xiaoye.doraemon.bag;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import java.util.UUID;

/**
 * Where a bag actually is right now. Everything is resolved from the live player
 * inventory on every use, so a bag that was dropped, stored or handed over is
 * unreachable immediately even if its id is still remembered.
 */
public final class BagLocator {
    /** The bag with that id, if the player really carries it. */
    public static BagSource find(Player player, UUID bagId) {
        if (bagId == null || player == null) return null;
        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
        BagSource worn = fromChest(chest, bagId);
        if (worn != null) return worn;
        Inventory inventory = player.getInventory();
        for (ItemStack stack : inventory.items) {
            if (BagData.isBag(stack) && bagId.equals(BagData.idOrNull(stack))) return BagSource.direct(stack);
        }
        for (ItemStack stack : inventory.offhand) {
            if (BagData.isBag(stack) && bagId.equals(BagData.idOrNull(stack))) return BagSource.direct(stack);
        }
        return null;
    }

    /**
     * The bag the quick slots act on: the most recently opened one while it is still
     * carried, then the worn chest slot, a bag installed in the worn chestplate, the
     * hotbar, the offhand and finally the first bag anywhere in the inventory.
     */
    public static UUID select(Player player) {
        if (player == null) return null;
        UUID remembered = BagState.lastOpened(player.getUUID());
        if (remembered != null && find(player, remembered) != null) return remembered;
        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
        if (BagData.isBag(chest)) {
            UUID worn = BagData.idOrNull(chest);
            if (worn != null) return worn;
        }
        UUID installed = BagData.installedId(chest);
        if (installed != null) return installed;
        Inventory inventory = player.getInventory();
        for (int i = 0; i < inventory.getSelectionSize(); i++) {
            UUID id = bagIdOf(inventory.items.get(i));
            if (id != null) return id;
        }
        for (ItemStack stack : inventory.offhand) {
            UUID id = bagIdOf(stack);
            if (id != null) return id;
        }
        for (int i = inventory.getSelectionSize(); i < inventory.items.size(); i++) {
            UUID id = bagIdOf(inventory.items.get(i));
            if (id != null) return id;
        }
        return null;
    }

    /** A bag worn directly, or the bag installed in the worn chestplate. */
    public static BagSource worn(Player player) {
        if (player == null) return null;
        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
        if (BagData.isBag(chest)) return BagSource.direct(chest);
        if (BagData.hasInstalledBag(chest)) return BagSource.installed(chest);
        return null;
    }

    public static boolean isWorn(Player player) {
        return worn(player) != null;
    }

    public static int carriedCount(Player player) {
        if (player == null) return 0;
        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
        int found = BagData.isBag(chest) || BagData.hasInstalledBag(chest) ? 1 : 0;
        Inventory inventory = player.getInventory();
        for (ItemStack stack : inventory.items) {
            if (BagData.isBag(stack)) found++;
        }
        for (ItemStack stack : inventory.offhand) {
            if (BagData.isBag(stack)) found++;
        }
        return found;
    }

    private static BagSource fromChest(ItemStack chest, UUID bagId) {
        if (bagId == null) return null;
        if (BagData.isBag(chest) && bagId.equals(BagData.idOrNull(chest))) return BagSource.direct(chest);
        if (BagData.hasInstalledBag(chest) && bagId.equals(BagData.installedId(chest))) return BagSource.installed(chest);
        return null;
    }

    private static UUID bagIdOf(ItemStack stack) {
        return BagData.isBag(stack) ? BagData.idOrNull(stack) : null;
    }

    private BagLocator() {}
}
