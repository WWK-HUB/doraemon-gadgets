package dev.xiaoye.doraemon.bag;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import dev.xiaoye.doraemon.equipment.GadgetEquipment;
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
        for (var equipped : GadgetEquipment.accessories(player)) {
            if (isBagAccessory(equipped) && bagId.equals(BagData.idOrNull(equipped.stack())))
                return BagSource.accessory(equipped);
        }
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
     * carried, then the worn chest slot, its installed bag, Curios belt/back slots,
     * the hotbar, the offhand and finally the first bag anywhere in the inventory.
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
        for (var equipped : GadgetEquipment.accessories(player)) {
            if (!isBagAccessory(equipped)) continue;
            UUID id = BagData.idOrNull(equipped.stack());
            if (id == null && !player.level().isClientSide) {
                id = BagData.ensureId(equipped.stack());
                equipped.commit().accept(equipped.stack());
            }
            if (id != null) return id;
        }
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

    /** One equipped bag, including a chest attachment or a supported accessory slot. */
    public static BagSource worn(Player player) {
        if (player == null) return null;
        var equipped = GadgetEquipment.bag(player);
        if (equipped == null) return null;
        return switch (equipped.source()) {
            case ATTACHMENT -> BagSource.installed(equipped.stack());
            case ACCESSORY -> BagSource.accessory(equipped);
            case ARMOR -> BagSource.direct(equipped.stack());
        };
    }

    public static boolean isWorn(Player player) {
        return worn(player) != null;
    }

    /** Explicit opening has a stable slot order; it does not change quick-slot selection. */
    public static BagSource forOpening(Player player) {
        if (player == null) return null;
        BagSource worn = worn(player);
        if (worn != null) return worn;
        if (BagData.isBag(player.getMainHandItem())) return BagSource.direct(player.getMainHandItem());
        if (BagData.isBag(player.getOffhandItem())) return BagSource.direct(player.getOffhandItem());
        for (ItemStack stack : player.getInventory().items)
            if (BagData.isBag(stack)) return BagSource.direct(stack);
        return null;
    }

    public static int occurrences(Player player, UUID id) {
        if (id == null) return 0;
        int count = 0;
        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
        if ((BagData.isBag(chest) && id.equals(BagData.idOrNull(chest))) || id.equals(BagData.installedId(chest))) count++;
        for (var equipped : GadgetEquipment.accessories(player))
            if (isBagAccessory(equipped) && id.equals(BagData.idOrNull(equipped.stack()))) count++;
        for (ItemStack stack : player.getInventory().items) if (BagData.isBag(stack) && id.equals(BagData.idOrNull(stack))) count++;
        for (ItemStack stack : player.getInventory().offhand) if (BagData.isBag(stack) && id.equals(BagData.idOrNull(stack))) count++;
        return count;
    }

    public static int carriedCount(Player player) {
        if (player == null) return 0;
        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
        int found = BagData.isBag(chest) || BagData.hasInstalledBag(chest) ? 1 : 0;
        for (var equipped : GadgetEquipment.accessories(player)) if (isBagAccessory(equipped)) found++;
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

    private static boolean isBagAccessory(GadgetEquipment.Equipped equipped) {
        return BagData.isBag(equipped.stack()) && (equipped.slot().equals("belt") || equipped.slot().equals("back"));
    }

    private BagLocator() {}
}
