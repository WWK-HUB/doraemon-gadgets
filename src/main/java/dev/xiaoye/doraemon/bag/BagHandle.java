package dev.xiaoye.doraemon.bag;

import net.minecraft.core.NonNullList;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import java.util.UUID;

/**
 * A live view of one bag: 108 storage slots and 9 ghost bindings held in memory
 * while the bag is used, written straight back into the bag stack on every change
 * so no second copy of an item ever exists.
 */
public final class BagHandle {
    private final Player player;
    private final UUID bagId;
    private final NonNullList<ItemStack> storage = NonNullList.withSize(BagTuning.STORAGE_SIZE, ItemStack.EMPTY);
    private final NonNullList<ItemStack> bindings = NonNullList.withSize(BagTuning.BINDING_COUNT, ItemStack.EMPTY);
    private BagSource source;

    public static BagHandle open(Player player, UUID bagId) {
        BagSource source = BagLocator.find(player, bagId);
        return source == null ? null : new BagHandle(player, bagId, source);
    }

    private BagHandle(Player player, UUID bagId, BagSource source) {
        this.player = player;
        this.bagId = bagId;
        this.source = source;
        ItemStack bag = source.bag();
        BagData.readStorage(bag, storage);
        BagData.readBindings(bag, bindings);
    }

    public UUID id() {
        return bagId;
    }

    /** Re-resolved on every call: a bag the player no longer carries is unreachable. */
    public boolean accessible() {
        return player.isAlive() && !player.isSpectator() && BagLocator.find(player, bagId) != null;
    }

    public NonNullList<ItemStack> storage() {
        return storage;
    }

    public NonNullList<ItemStack> bindings() {
        return bindings;
    }

    /** The bag stack behind this handle, for read-only checks such as the shown id. */
    public ItemStack bagStack() {
        return source.bag();
    }

    public ItemStack binding(int slot) {
        return slot >= 0 && slot < bindings.size() ? bindings.get(slot) : ItemStack.EMPTY;
    }

    /** Writes both lists into the bag stack. Falls back to the last known location. */
    public void flush() {
        BagSource target = BagLocator.find(player, bagId);
        if (target == null) target = source;
        if (target == null) return;
        source = target;
        ItemStack bag = target.bag();
        if (bag.isEmpty()) return;
        BagData.writeStorage(bag, storage);
        BagData.writeBindings(bag, bindings);
        target.commit(bag);
        player.getInventory().setChanged();
    }

    /** True only when the bag still holds a stack matching the binding template. */
    public int findBound(int quickSlot) {
        return BagContents.findMatch(storage, binding(quickSlot));
    }

    public boolean canStore(ItemStack stack) {
        return BagContents.canInsert(storage, stack);
    }

    public boolean store(ItemStack stack) {
        return BagContents.insert(storage, stack);
    }
}
