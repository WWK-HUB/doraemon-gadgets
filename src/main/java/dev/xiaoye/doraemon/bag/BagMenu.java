package dev.xiaoye.doraemon.bag;

import dev.xiaoye.doraemon.registry.GadgetRegistry;
import net.minecraft.core.NonNullList;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundContainerSetDataPacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import java.util.List;
import java.util.UUID;

/**
 * The one bag screen: 9 ghost quick slots, 54 storage slots per page and the whole
 * player inventory. Handed right-click and the inventory entry open this same class,
 * so both paths always carry the full feature set.
 */
public final class BagMenu extends AbstractContainerMenu {
    public static final int BINDING_Y = 18;
    public static final int STORAGE_Y = 36;
    public static final int INVENTORY_Y = 156;
    public static final int HOTBAR_Y = 214;
    public static final int IMAGE_WIDTH = 176;
    public static final int IMAGE_HEIGHT = 236;
    private static final int STORAGE_END = BagTuning.BINDING_COUNT + BagTuning.PAGE_SIZE;

    private final UUID bagId;
    private final String label;
    private final ServerPlayer owner;
    private final DataSlot page = DataSlot.standalone();
    private final BagHandle handle;

    /** Client side: the contents arrive through the open packet and slot updates. */
    public BagMenu(int windowId, Inventory inventory, FriendlyByteBuf data) {
        this(windowId, inventory, data.readUUID(), data.readUtf(16), null);
    }

    public BagMenu(int windowId, Inventory inventory, UUID bagId, String label, BagHandle handle) {
        super(GadgetRegistry.BAG_MENU.get(), windowId);
        this.bagId = bagId;
        this.label = label;
        this.handle = handle;
        this.owner = inventory.player instanceof ServerPlayer server ? server : null;
        Container storage = new SlotList(handle != null ? handle.storage()
                : NonNullList.withSize(BagTuning.STORAGE_SIZE, ItemStack.EMPTY), handle);
        Container bindingViews = new SlotList(handle != null ? handle.bindings()
                : NonNullList.withSize(BagTuning.BINDING_COUNT, ItemStack.EMPTY), handle);
        for (int i = 0; i < BagTuning.BINDING_COUNT; i++) {
            addSlot(new GhostSlot(bindingViews, i, 8 + i * 18, BINDING_Y));
        }
        for (int i = 0; i < BagTuning.PAGE_SIZE; i++) {
            addSlot(new PageSlot(storage, i, 8 + (i % 9) * 18, STORAGE_Y + (i / 9) * 18));
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inventory, 9 + row * 9 + col, 8 + col * 18, INVENTORY_Y + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(inventory, col, 8 + col * 18, HOTBAR_Y));
        }
        addDataSlot(page);
    }

    public String label() {
        return label;
    }

    public boolean matches(UUID other) {
        return bagId != null && bagId.equals(other);
    }

    public int page() {
        return page.get();
    }

    public boolean isServerSide() {
        return handle != null;
    }

    /** Only a bag the player still carries keeps this screen open. */
    @Override public boolean stillValid(Player player) {
        return handle == null || handle.accessible();
    }

    /** The page flips through the vanilla container-button channel. */
    @Override public boolean clickMenuButton(Player player, int id) {
        if (id != BagTuning.PAGE_BUTTON || handle == null || !stillValid(player)) return false;
        setPage((page.get() + 1) % BagTuning.PAGE_COUNT);
        return true;
    }

    public void setPage(int next) {
        page.set(Math.floorMod(next, BagTuning.PAGE_COUNT));
        if (owner == null) return;
        // The client must learn the page before the new slot contents arrive, so both
        // are sent here instead of relying on the tick order of the vanilla broadcast.
        owner.connection.send(new ClientboundContainerSetDataPacket(containerId, 0, page.get()));
        int stateId = incrementStateId();
        for (int i = 0; i < BagTuning.PAGE_SIZE; i++) {
            Slot slot = slots.get(BagTuning.BINDING_COUNT + i);
            owner.connection.send(new ClientboundContainerSetSlotPacket(containerId, stateId, slot.index, slot.getItem()));
        }
    }

    /**
     * A binding is a ghost reference: clicking a quick slot with an item in hand only
     * records that item as a template, and a right click clears it. No item moves.
     */
    @Override public void clicked(int slotId, int button, ClickType clickType, Player player) {
        if (!stillValid(player)) return;
        if (slotId >= 0 && slotId < BagTuning.BINDING_COUNT) {
            if (clickType == ClickType.PICKUP && handle != null) {
                if (button == 1) clearBinding(player, slotId);
                else if (button == 0 && !getCarried().isEmpty()) setBinding(player, slotId, getCarried());
            }
            return;
        }
        super.clicked(slotId, button, clickType, player);
    }

    private void setBinding(Player player, int index, ItemStack carried) {
        if (!BagRules.isBindable(carried)) {
            BagService.tell(player, "cannot_bind");
            return;
        }
        handle.bindings().set(index, carried.copyWithCount(1));
        handle.flush();
        broadcastChanges();
        BagService.tell(player, "bound", index + 1);
    }

    private void clearBinding(Player player, int index) {
        if (handle.bindings().get(index).isEmpty()) return;
        handle.bindings().set(index, ItemStack.EMPTY);
        handle.flush();
        broadcastChanges();
        BagService.tell(player, "unbound", index + 1);
    }

    @Override public ItemStack quickMoveStack(Player player, int index) {
        if (!stillValid(player) || index < 0 || index >= slots.size()) return ItemStack.EMPTY;
        Slot slot = slots.get(index);
        if (slot == null || !slot.hasItem() || index < BagTuning.BINDING_COUNT) return ItemStack.EMPTY;
        ItemStack before = slot.getItem();
        ItemStack result = before.copy();
        int inventoryStart = STORAGE_END;
        int inventoryEnd = slots.size();
        int hotbarStart = inventoryEnd - 9;
        if (index < STORAGE_END) {
            if (!moveItemStackTo(before, inventoryStart, inventoryEnd, true)) return ItemStack.EMPTY;
        } else if (index < hotbarStart) {
            // Player rows: the bag first, then the hotbar. Bag slots refuse nested bags.
            if (!moveItemStackTo(before, BagTuning.BINDING_COUNT, STORAGE_END, false)
                    && !moveItemStackTo(before, hotbarStart, inventoryEnd, false)) return ItemStack.EMPTY;
        } else {
            if (!moveItemStackTo(before, BagTuning.BINDING_COUNT, STORAGE_END, false)
                    && !moveItemStackTo(before, inventoryStart, hotbarStart, false)) return ItemStack.EMPTY;
        }
        if (before.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        if (before.getCount() == result.getCount()) return ItemStack.EMPTY;
        slot.onTake(player, before);
        return result;
    }

    @Override public void removed(Player player) {
        super.removed(player);
        // Slot writes are already persisted. Closing must never write an old snapshot.
    }

    /** Storage slot for the current page; only the index mapping changes per page. */
    private final class PageSlot extends Slot {
        private final int local;
        private PageSlot(Container container, int local, int x, int y) {
            super(container, local, x, y);
            this.local = local;
        }
        @Override public int getContainerSlot() { return page.get() * BagTuning.PAGE_SIZE + local; }
        @Override public ItemStack getItem() { return container.getItem(getContainerSlot()); }
        @Override public void set(ItemStack stack) {
            container.setItem(getContainerSlot(), stack);
            setChanged();
        }
        @Override public ItemStack remove(int amount) { return container.removeItem(getContainerSlot(), amount); }
        @Override public boolean hasItem() { return !getItem().isEmpty(); }
        @Override public boolean mayPlace(ItemStack stack) { return BagRules.canStore(stack); }
    }

    /** Ghost quick slot: never movable, only its binding reference changes. */
    private static final class GhostSlot extends Slot {
        private GhostSlot(Container container, int index, int x, int y) { super(container, index, x, y); }
        @Override public boolean mayPlace(ItemStack stack) { return false; }
        @Override public boolean mayPickup(Player player) { return false; }
    }

    /** Container view over one list; every write is written straight into the bag. */
    private static final class SlotList implements Container {
        private final List<ItemStack> items;
        private final BagHandle handle;
        private SlotList(List<ItemStack> items, BagHandle handle) {
            this.items = items;
            this.handle = handle;
        }
        private void changed() {
            if (handle != null) handle.flush();
        }
        @Override public int getContainerSize() { return items.size(); }
        @Override public boolean isEmpty() { return BagContents.isEmpty(items); }
        @Override public ItemStack getItem(int slot) { return items.get(slot); }
        @Override public ItemStack removeItem(int slot, int amount) {
            ItemStack stack = items.get(slot);
            if (stack.isEmpty()) return ItemStack.EMPTY;
            ItemStack result = stack.split(amount);
            if (stack.isEmpty()) items.set(slot, ItemStack.EMPTY);
            changed();
            return result;
        }
        @Override public ItemStack removeItemNoUpdate(int slot) {
            ItemStack result = BagContents.take(items, slot);
            changed();
            return result;
        }
        @Override public void setItem(int slot, ItemStack stack) {
            items.set(slot, stack);
            changed();
        }
        @Override public void setChanged() { changed(); }
        @Override public boolean stillValid(Player player) { return true; }
        @Override public boolean canPlaceItem(int slot, ItemStack stack) { return BagRules.canStore(stack); }
        @Override public void clearContent() {
            for (int i = 0; i < items.size(); i++) items.set(i, ItemStack.EMPTY);
            changed();
        }
    }
}
