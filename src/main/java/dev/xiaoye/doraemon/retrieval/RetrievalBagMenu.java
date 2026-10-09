package dev.xiaoye.doraemon.retrieval;

import dev.xiaoye.doraemon.registry.GadgetRegistry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import java.util.*;

/** Virtual extraction slots above a real vanilla player inventory and cursor. */
public final class RetrievalBagMenu extends AbstractContainerMenu {
    public static final int PAGE_SIZE = 54;
    private final UUID bag;
    private final ServerPlayer owner;
    private final RetrievalResources resources;
    private final SimpleContainer display = new SimpleContainer(PAGE_SIZE);
    private List<RetrievalResources.Entry> entries = List.of();
    private CompoundTag view = new CompoundTag();
    private UUID source;
    private String query = "";
    private Set<String> localizedMatches = Set.of();
    private int row, revision;
    private long nextRefresh;
    private boolean closed;

    public RetrievalBagMenu(int id, Inventory inventory, FriendlyByteBuf data) {
        this(id, inventory, data.readUUID());
    }
    public RetrievalBagMenu(int id, Inventory inventory, UUID bag) {
        super(GadgetRegistry.RETRIEVAL_BAG_MENU.get(), id);
        this.bag = bag;
        owner = inventory.player instanceof ServerPlayer player ? player : null;
        resources = owner == null ? null : new RetrievalResources(owner, bag);
        for (int i = 0; i < PAGE_SIZE; i++) addSlot(new Slot(display, i, 8 + i % 9 * 18, 42 + i / 9 * 18) {
            @Override public boolean mayPlace(ItemStack stack) { return false; }
            @Override public boolean mayPickup(Player player) { return false; }
        });
        for (int r = 0; r < 3; r++) for (int col = 0; col < 9; col++)
            addPlayerSlot(inventory, 9 + r * 9 + col, 8 + col * 18, 164 + r * 18);
        for (int col = 0; col < 9; col++) addPlayerSlot(inventory, col, 8 + col * 18, 222);
        if (owner != null) refresh(true);
    }
    private void addPlayerSlot(Inventory inventory, int index, int x, int y) {
        addSlot(new Slot(inventory, index, x, y) {
            @Override public boolean mayPickup(Player player) { return !bag.equals(RetrievalBagItem.id(getItem())); }
            @Override public boolean mayPlace(ItemStack stack) { return !bag.equals(RetrievalBagItem.id(getItem())); }
        });
    }
    public UUID bagId() { return bag; }
    public int page() { return row; }
    public int pageCount() { return Math.max(1, (entries.size() + 8) / 9 - 5); }
    public int revision() { return revision; }
    public CompoundTag view() { return view.copy(); }
    public String status(UUID binding) { return resources == null ? "UNLOADED" : resources.status(binding); }
    public void appendSnapshot(CompoundTag tag) {
        tag.putInt("Menu", containerId); tag.putUUID("Bag", bag); tag.putInt("Revision", revision);
        tag.putInt("Row", row); tag.putInt("Rows", pageCount()); tag.putString("Query", query);
        if (source != null) tag.putUUID("Filter", source);
        tag.put("Entries", view.getList("Entries", 10).copy());
    }
    public void refresh(boolean load) {
        if (resources == null || closed) return;
        var saved = RetrievalBagData.get(owner.server).bag(bag);
        entries = RetrievalResources.filter(resources.scan(load, source), source, query, saved, localizedMatches);
        row = Math.max(0, Math.min(row, pageCount() - 1));
        rebuildView(); nextRefresh = owner.serverLevel().getGameTime() + 40;
    }
    private void rebuildView() {
        CompoundTag next = new CompoundTag(); ListTag rows = new ListTag();
        var saved = owner == null ? null : RetrievalBagData.get(owner.server).bag(bag);
        for (int i = 0; i < PAGE_SIZE; i++) {
            int index = row * 9 + i;
            if (index < entries.size()) {
                var entry = entries.get(index); rows.add(entry.save(saved)); display.setItem(i, entry.icon.copyWithCount(1));
            } else { rows.add(new CompoundTag()); display.setItem(i, ItemStack.EMPTY); }
        }
        next.put("Entries", rows); next.putInt("Row", row); next.putInt("Rows", pageCount());
        next.putString("Query", query); if (source != null) next.putUUID("Filter", source);
        if (!next.equals(view)) { view = next; revision++; }
    }
    public void filter(UUID binding, String text) {
        filter(binding, text, Set.of());
    }
    public void filter(UUID binding, String text, Set<String> localizedMatches) {
        this.localizedMatches = Set.copyOf(localizedMatches);
        source = binding; query = text.length() > 48 ? text.substring(0, 48) : text; row = 0;
        refresh(true); publish();
    }
    private void publish() { if (owner != null) RetrievalBagService.refresh(owner); }
    @Override public boolean stillValid(Player player) {
        return !closed && (owner == null || player == owner && player.isAlive() && !player.isSpectator()
                && RetrievalBagService.holds(owner, bag));
    }
    @Override public void broadcastChanges() {
        if (owner != null && stillValid(owner) && owner.serverLevel().getGameTime() >= nextRefresh) {
            refresh(false); publish();
        }
        super.broadcastChanges();
    }
    public void clickResource(int expectedRevision, int slot, int button, boolean shift) {
        if (expectedRevision != revision || owner == null || slot < 0 || slot >= PAGE_SIZE) { publish(); return; }
        clicked(slot, button, shift ? ClickType.QUICK_MOVE : ClickType.PICKUP, owner);
    }
    @Override public void clicked(int slot, int button, ClickType type, Player player) {
        if (!stillValid(player)) return;
        if (slot >= 0 && slot < PAGE_SIZE) {
            if (owner == null || (type != ClickType.PICKUP && type != ClickType.QUICK_MOVE)
                    || button < 0 || button > 1 || type == ClickType.QUICK_MOVE && button != 0) return;
            int index = row * 9 + slot; if (index >= entries.size()) return;
            var requested = entries.get(index);
            // Resolve the selected identity again, without letting a changed sort order retarget the click.
            var saved = RetrievalBagData.get(owner.server).bag(bag);
            var live = RetrievalResources.filter(resources.scan(true, source), source, query, saved, localizedMatches);
            var entry = live.stream().filter(e -> e.kind.equals(requested.kind) && e.fluid.equals(requested.fluid)
                    && Objects.equals(e.entity, requested.entity) && ItemStack.isSameItemSameTags(e.icon, requested.icon)).findFirst().orElse(null);
            if (entry == null) { refresh(false); publish(); return; }
            if (!entry.kind.equals("ITEM")) {
                RetrievalBagService.selectResource(owner, bag, entry);
                return;
            }
            if (type == ClickType.QUICK_MOVE) {
                int remaining = (int)Math.min(entry.count, Integer.MAX_VALUE);
                while (remaining > 0) {
                    int capacity = RetrievalContainers.capacity(owner, entry.icon);
                    if (capacity <= 0) break;
                    ItemStack taken = resources.extract(entry, Math.min(remaining, capacity));
                    if (taken.isEmpty()) break;
                    remaining -= taken.getCount();
                    owner.getInventory().add(taken);
                    if (!taken.isEmpty()) owner.drop(taken, false);
                }
            } else {
                ItemStack carried = getCarried();
                if (!carried.isEmpty() && !ItemStack.isSameItemSameTags(carried, entry.icon)) return;
                int stack = (int)Math.min(entry.count, entry.icon.getMaxStackSize());
                int desired = button == 1 ? (stack + 1) / 2 : stack;
                int space = entry.icon.getMaxStackSize() - carried.getCount();
                ItemStack taken = resources.extract(entry, Math.min(desired, space));
                if (!taken.isEmpty()) { if (carried.isEmpty()) setCarried(taken); else carried.grow(taken.getCount()); }
            }
            refresh(false); super.broadcastChanges(); publish(); return;
        }
        super.clicked(slot, button, type, player);
    }
    @Override public boolean canTakeItemForPickAll(ItemStack stack, Slot slot) { return slot.container != display && super.canTakeItemForPickAll(stack, slot); }
    @Override public boolean clickMenuButton(Player player, int button) {
        if (owner == null || !stillValid(player) || (button != 0 && button != 1)) return false;
        row = Math.max(0, Math.min(row + (button == 0 ? -1 : 1), pageCount() - 1));
        rebuildView(); super.broadcastChanges(); publish(); return true;
    }
    @Override public ItemStack quickMoveStack(Player player, int index) {
        if (index < PAGE_SIZE || index >= slots.size() || !stillValid(player)) return ItemStack.EMPTY;
        Slot slot = slots.get(index); if (!slot.hasItem() || !slot.mayPickup(player)) return ItemStack.EMPTY;
        ItemStack before = slot.getItem().copy(), remaining = before.copy();
        int split = PAGE_SIZE + 27;
        if (!moveItemStackTo(remaining, index < split ? split : PAGE_SIZE, index < split ? slots.size() : split, false)) return ItemStack.EMPTY;
        slot.setByPlayer(remaining.isEmpty() ? ItemStack.EMPTY : remaining); slot.onTake(player, before.copyWithCount(before.getCount() - remaining.getCount()));
        return before;
    }
    @Override public void removed(Player player) {
        if (closed) return;
        closed = true; super.removed(player);
        if (resources != null) resources.close();
        if (owner != null) RetrievalBagService.menuClosed(player.getUUID(), bag);
    }
}
