package dev.xiaoye.doraemon.timecloth;

import dev.xiaoye.doraemon.registry.GadgetRegistry;
import dev.xiaoye.doraemon.network.TimeClothNetwork;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;

/** One real input stack, one locked original cloth; vanilla slot/state-id transport handles all transfers. */
public final class TimeClothMenu extends AbstractContainerMenu {
    private final SimpleContainer input = new SimpleContainer(1);
    private final Inventory inventory;
    private final int clothSlot;
    private final ItemStack cloth;
    private final DataSlot mode = DataSlot.standalone(), revision = DataSlot.standalone();
    private ItemStack snapshot = ItemStack.EMPTY;
    private long nextUse;
    private boolean closed;
    public TimeClothMenu(int id, Inventory inventory, FriendlyByteBuf data) { this(id, inventory, data.readVarInt()); }
    public TimeClothMenu(int id, Inventory inventory, int clothSlot) {
        super(GadgetRegistry.TIME_CLOTH_MENU.get(), id);
        this.inventory = inventory; this.clothSlot = clothSlot;
        cloth = clothSlot >= 0 && clothSlot < inventory.getContainerSize() ? inventory.getItem(clothSlot) : ItemStack.EMPTY;
        mode.set(TimeClothItem.forward(cloth) ? 1 : 0);
        addSlot(new Slot(input, 0, 26, 50) {
            @Override public boolean mayPlace(ItemStack stack) { return !(stack.getItem() instanceof TimeClothItem); }
            @Override public int getMaxStackSize() { return 1; }
        });
        for (int row = 0; row < 3; row++) for (int col = 0; col < 9; col++) playerSlot(9 + row * 9 + col, 8 + col * 18, 124 + row * 18);
        for (int col = 0; col < 9; col++) playerSlot(col, 8 + col * 18, 182);
        addDataSlot(mode); addDataSlot(revision);
    }
    private void playerSlot(int slot, int x, int y) {
        addSlot(new Slot(inventory, slot, x, y) {
            @Override public boolean mayPickup(Player player) { return slot != clothSlot; }
            @Override public boolean mayPlace(ItemStack stack) { return slot != clothSlot; }
        });
    }
    public boolean forward() { return mode.get() == 1; }
    public int revision() { return revision.get(); }
    public ItemStack target() { return input.getItem(0); }
    public TimeClothChanges.ItemChange preview() { return TimeClothChanges.item(target(), forward()); }
    public boolean canAfford() { return TimeClothChanges.canPay(inventory.getItem(clothSlot), inventory.player, preview().cost()); }
    public int useCost() { return dev.xiaoye.doraemon.equipment.GadgetDurability.cost(inventory.getItem(clothSlot), inventory.player, preview().cost()); }
    @Override public boolean stillValid(Player player) {
        return !closed && (player.level().isClientSide || player == inventory.player && player.isAlive() && !player.isSpectator()
                && clothSlot >= 0 && clothSlot < inventory.getContainerSize() && inventory.getItem(clothSlot) == cloth
                && !cloth.isEmpty() && cloth.getItem() instanceof TimeClothItem);
    }
    private void refresh() {
        if (inventory.player.level().isClientSide) return;
        int currentMode = TimeClothItem.forward(cloth) ? 1 : 0;
        if (!ItemStack.matches(snapshot, target()) || mode.get() != currentMode) {
            snapshot = target().copy(); mode.set(currentMode); revision.set((revision.get() + 1) & 32767);
        }
    }
    @Override public void broadcastChanges() { refresh(); super.broadcastChanges(); }
    @Override public boolean clickMenuButton(Player player, int button) {
        if (player.level().isClientSide || !stillValid(player)) return false;
        refresh();
        if (button != revision.get()) { TimeClothItem.tell(player, TimeClothChanges.Reason.STALE); broadcastChanges(); return false; }
        if (player.level().getGameTime() < nextUse) return false;
        var plan = preview();
        if (!plan.ready()) { TimeClothItem.tell(player, plan.reason()); return false; }
        if (!TimeClothChanges.canPay(cloth, player, plan.cost())) { TimeClothItem.tell(player, TimeClothChanges.Reason.DURABILITY); return false; }
        // Mutate this very stack once; there is no result slot or reconstructed output stack.
        target().setDamageValue(plan.damage()); input.setChanged();
        boolean forward = forward();
        TimeClothItem.pay(player, cloth, plan.cost(), clothSlot == 40 ? net.minecraft.world.InteractionHand.OFF_HAND : net.minecraft.world.InteractionHand.MAIN_HAND);
        nextUse = player.level().getGameTime() + 5;
        if (player.level() instanceof net.minecraft.server.level.ServerLevel level)
            TimeClothNetwork.animate(level, player.position().add(0, 1, 0), .7F, forward);
        broadcastChanges();
        if (cloth.isEmpty() && player instanceof net.minecraft.server.level.ServerPlayer server) server.closeContainer();
        return true;
    }
    @Override public void clicked(int slot, int button, ClickType type, Player player) {
        if (!stillValid(player) || type == ClickType.SWAP && button == clothSlot) return;
        super.clicked(slot, button, type, player);
    }
    @Override public ItemStack quickMoveStack(Player player, int index) {
        if (!stillValid(player) || index < 0 || index >= slots.size()) return ItemStack.EMPTY;
        Slot slot = slots.get(index);
        if (!slot.hasItem() || !slot.mayPickup(player)) return ItemStack.EMPTY;
        ItemStack actual = slot.getItem(), before = actual.copy();
        if (index == 0) { if (!moveItemStackTo(actual, 1, slots.size(), true)) return ItemStack.EMPTY; }
        else if (!slots.get(0).mayPlace(actual) || !moveItemStackTo(actual, 0, 1, false)) return ItemStack.EMPTY;
        if (actual.isEmpty()) slot.setByPlayer(ItemStack.EMPTY); else slot.setChanged();
        slot.onTake(player, actual); return before;
    }
    @Override public void removed(Player player) {
        if (closed) return;
        closed = true; super.removed(player);
        if (!player.level().isClientSide) {
            ItemStack actual = input.removeItemNoUpdate(0);
            if (!actual.isEmpty()) {
                // Vanilla clearContainer drops input when a connection is already closed.
                // Return it before player save even on disconnect; full inventories still drop safely.
                if (player.isAlive()) player.getInventory().placeItemBackInInventory(actual);
                else player.drop(actual, false);
            }
        }
    }
}
