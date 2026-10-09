package dev.xiaoye.doraemon.retrieval;

import dev.xiaoye.doraemon.retrieval.RetrievalBagData.ContainerBinding;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.CompoundContainer;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.SlotItemHandler;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.HashMap;
import java.util.Map;

/** Vanilla containers and Forge item handlers are queried only when the player asks. */
public final class RetrievalContainers {
    private record Target(ServerLevel level, BlockPos first, BlockPos second, ResourceLocation type,
                          BlockEntity firstEntity, BlockEntity secondEntity, Storage storage) {}
    private interface Storage {
        default IItemHandler handler() { return null; }
        int size();
        ItemStack get(int slot);
        default ItemStack available(int slot) { return get(slot); }
        ItemStack extract(ServerPlayer player, int slot, int amount);
    }
    private static Storage storage(BlockEntity be, Container combined) {
        if (combined != null) return new Storage() {
            public int size() { return combined.getContainerSize(); }
            public ItemStack get(int slot) { return combined.getItem(slot); }
            public ItemStack extract(ServerPlayer player, int slot, int amount) {
                Slot source = containerSlot(player, be, combined, slot);
                if (!source.mayPickup(player)) return ItemStack.EMPTY;
                ItemStack taken = source.remove(amount);
                if (!taken.isEmpty()) source.onTake(player, taken);
                return taken;
            }
        };
        ResourceLocation blockId = ForgeRegistries.BLOCKS.getKey(be.getBlockState().getBlock());
        if (be instanceof Container container && blockId != null && blockId.getNamespace().equals("minecraft"))
            return storage(be, container);
        IItemHandler handler = be.getCapability(ForgeCapabilities.ITEM_HANDLER).resolve().orElse(null);
        if (handler == null) return be instanceof Container container ? storage(be, container) : null;
        return new Storage() {
            public IItemHandler handler() { return handler; }
            public int size() { return handler.getSlots(); }
            public ItemStack get(int slot) { return handler.getStackInSlot(slot); }
            public ItemStack available(int slot) {
                ItemStack current = handler.getStackInSlot(slot);
                return current.isEmpty() ? ItemStack.EMPTY : handler.extractItem(slot, current.getCount(), true);
            }
            public ItemStack extract(ServerPlayer player, int slot, int amount) { return handler.extractItem(slot, amount, false); }
        };
    }
    private static Target target(ServerLevel level, BlockPos clicked) {
        BlockState state = level.getBlockState(clicked);
        if (!dev.xiaoye.doraemon.compat.CompatRules.blockAllowed(state,
                dev.xiaoye.doraemon.compat.CompatTags.STORAGE_ALLOWED, dev.xiaoye.doraemon.compat.CompatTags.STORAGE_DENIED)) return null;
        BlockEntity clickedEntity = level.getBlockEntity(clicked);
        if (clickedEntity == null) return null;
        BlockPos other = null;
        if (state.getBlock() instanceof ChestBlock && state.hasProperty(ChestBlock.TYPE)
                && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
            Direction direction = ChestBlock.getConnectedDirection(state);
            other = clicked.relative(direction);
            BlockState secondState = level.getBlockState(other);
            if (secondState.getBlock() != state.getBlock() || !secondState.hasProperty(ChestBlock.TYPE)
                    || secondState.getValue(ChestBlock.TYPE) == ChestType.SINGLE) return null;
        }
        BlockPos first = clicked;
        if (other != null && (other.getX() < clicked.getX() || other.getX() == clicked.getX() && other.getZ() < clicked.getZ())) {
            first = other; other = clicked;
        }
        BlockEntity firstEntity = level.getBlockEntity(first);
        BlockEntity secondEntity = other == null ? null : level.getBlockEntity(other);
        if (firstEntity == null || other != null && secondEntity == null) return null;
        if (other != null && !dev.xiaoye.doraemon.compat.CompatRules.blockAllowed(level.getBlockState(other),
                dev.xiaoye.doraemon.compat.CompatTags.STORAGE_ALLOWED, dev.xiaoye.doraemon.compat.CompatTags.STORAGE_DENIED)) return null;
        Container combined = secondEntity != null && ForgeRegistries.BLOCKS.getKey(state.getBlock()).getNamespace().equals("minecraft")
                && firstEntity instanceof Container a && secondEntity instanceof Container b
                ? new CompoundContainer(a, b) : null;
        Storage storage = storage(firstEntity, combined);
        if (storage == null) return null;
        return new Target(level, first.immutable(), other == null ? null : other.immutable(),
                ForgeRegistries.BLOCKS.getKey(state.getBlock()), firstEntity, secondEntity, storage);
    }
    private static UUID identity(BlockEntity be) {
        return be.getPersistentData().hasUUID(RetrievalBagData.CONTAINER_ID)
                ? be.getPersistentData().getUUID(RetrievalBagData.CONTAINER_ID) : null;
    }
    public static boolean bind(ServerPlayer player, UUID bagId, BlockPos pos, String name) {
        ServerLevel level = player.serverLevel();
        if (player.distanceToSqr(pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5) > 64) return false;
        Target target = target(level, pos); if (target == null || !permitted(player, target)) return false;
        UUID identity = identity(target.firstEntity);
        if (identity == null && target.secondEntity != null) identity = identity(target.secondEntity);
        if (identity == null) identity = UUID.randomUUID();
        RetrievalBagData data = RetrievalBagData.get(player.server);
        UUID found = identity;
        if (data.bag(bagId).containers.stream().anyMatch(b -> b.identity.equals(found))) return false;
        target.firstEntity.getPersistentData().putUUID(RetrievalBagData.CONTAINER_ID, identity);
        target.firstEntity.setChanged();
        if (target.secondEntity != null) {
            target.secondEntity.getPersistentData().putUUID(RetrievalBagData.CONTAINER_ID, identity);
            target.secondEntity.setChanged();
        }
        ContainerBinding binding = new ContainerBinding(UUID.randomUUID(), name,
                level.dimension().location(), target.first, target.second, target.type, identity);
        binding.slots = target.storage.size();
        data.bag(bagId).containers.add(binding);
        data.changed(); return true;
    }
    public static boolean isContainer(ServerLevel level, BlockPos pos) { return target(level, pos) != null; }
    private static ServerLevel level(ServerPlayer player, ContainerBinding binding) {
        return player.server.getLevel(ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION, binding.dimension));
    }
    private static Target valid(ServerLevel level, ContainerBinding binding) {
        if (level == null) return null;
        Target target = target(level, binding.first);
        if (target == null || !target.first.equals(binding.first) ||
                !java.util.Objects.equals(target.second, binding.second) || !target.type.equals(binding.blockType) ||
                !binding.identity.equals(identity(target.firstEntity)) ||
                target.secondEntity != null && !binding.identity.equals(identity(target.secondEntity))) return null;
        return target;
    }
    private static boolean permitted(ServerPlayer player, Target target) {
        return player.isAlive() && !player.isSpectator() && player.getAbilities().mayBuild
                && target.level.mayInteract(player, target.first)
                && (target.second == null || target.level.mayInteract(player, target.second))
                && (!(target.firstEntity instanceof BaseContainerBlockEntity container) || container.canOpen(player))
                && (!(target.secondEntity instanceof BaseContainerBlockEntity container) || container.canOpen(player))
                && customContainerAllows(player, target.firstEntity)
                && (target.secondEntity == null || customContainerAllows(player, target.secondEntity))
                && dev.xiaoye.doraemon.compat.CompatRules.mayAccess(player, target.level, target.first,
                dev.xiaoye.doraemon.compat.CompatAccessEvent.Action.STORAGE)
                && (target.second == null || dev.xiaoye.doraemon.compat.CompatRules.mayAccess(player, target.level, target.second,
                dev.xiaoye.doraemon.compat.CompatAccessEvent.Action.STORAGE));
    }
    private static boolean customContainerAllows(ServerPlayer player, BlockEntity be) {
        ResourceLocation id = ForgeRegistries.BLOCKS.getKey(be.getBlockState().getBlock());
        return id != null && (id.getNamespace().equals("minecraft") || !(be instanceof Container container)
                || container.stillValid(player));
    }
    private static Slot containerSlot(ServerPlayer player, BlockEntity be, Container container, int slotIndex) {
        return new Slot(container, slotIndex, 0, 0) {
            @Override public boolean mayPickup(Player user) { return container.canTakeItem(user.getInventory(), slotIndex, getItem()); }
            @Override public boolean mayPlace(ItemStack stack) { return container.canPlaceItem(slotIndex, stack); }
            @Override public int getMaxStackSize() {
                return be instanceof net.minecraft.world.level.block.entity.BrewingStandBlockEntity && slotIndex < 3
                        ? 1 : super.getMaxStackSize();
            }
            @Override public int getMaxStackSize(ItemStack stack) {
                return be instanceof AbstractFurnaceBlockEntity && slotIndex == 1 && stack.is(net.minecraft.world.item.Items.BUCKET)
                        ? 1 : super.getMaxStackSize(stack);
            }
            @Override public void onTake(Player user, ItemStack taken) {
                if (be instanceof AbstractFurnaceBlockEntity furnace && slotIndex == 2 && !taken.isEmpty()) {
                    taken.onCraftedBy(user.level(), user, taken.getCount());
                    furnace.awardUsedRecipesAndPopExperience(player);
                    ForgeEventFactory.firePlayerSmeltedEvent(user, taken);
                }
                if (be instanceof net.minecraft.world.level.block.entity.BrewingStandBlockEntity && slotIndex < 3 && !taken.isEmpty()) {
                    ForgeEventFactory.onPlayerBrewedPotion(user, taken);
                    net.minecraft.advancements.CriteriaTriggers.BREWED_POTION.trigger(player,
                            net.minecraft.world.item.alchemy.PotionUtils.getPotion(taken));
                }
                super.onTake(user, taken);
            }
        };
    }
    public static boolean valid(ServerPlayer player, ContainerBinding binding) {
        ServerLevel level = level(player, binding); if (level == null) return false;
        BlockPos max = binding.second == null ? binding.first : binding.second;
        try (RetrievalChunks ignored = new RetrievalChunks(level, binding.first, max)) {
            Target target = valid(level, binding);
            return target != null && permitted(player, target);
        }
    }
    /** Read copies for a virtual catalogue; no source inventory remains open or pinned. */
    public static String visit(ServerPlayer player, ContainerBinding binding,
                               java.util.function.BiConsumer<Integer, ItemStack> visitor) {
        ServerLevel level = level(player, binding);
        if (level == null) return "UNAVAILABLE";
        try (RetrievalChunks ignored = new RetrievalChunks(level, binding.first,
                binding.second == null ? binding.first : binding.second)) {
            Target target = valid(level, binding);
            if (target == null) return "INVALID";
            if (!permitted(player, target)) return "DENIED";
            for (int i = 0; i < target.storage.size(); i++) {
                ItemStack stack = target.storage.available(i);
                if (!stack.isEmpty()) visitor.accept(i, stack.copy());
            }
            return "NORMAL";
        }
    }
    /** Revalidate identity and current stock on each real extraction, including output hooks. */
    public static ItemStack extract(ServerPlayer player, ContainerBinding binding, int slot,
                                    ItemStack expected, int amount) {
        if (amount <= 0 || expected.isEmpty()) return ItemStack.EMPTY;
        ServerLevel level = level(player, binding);
        if (level == null) return ItemStack.EMPTY;
        try (RetrievalChunks ignored = new RetrievalChunks(level, binding.first,
                binding.second == null ? binding.first : binding.second)) {
            Target target = valid(level, binding);
            if (target == null || !permitted(player, target) || slot < 0 || slot >= target.storage.size()) return ItemStack.EMPTY;
            ItemStack current = target.storage.get(slot);
            if (!ItemStack.isSameItemSameTags(current, expected)) return ItemStack.EMPTY;
            return target.storage.extract(player, slot, Math.min(amount, current.getCount()));
        }
    }
    public static final class Entry {
        public final ItemStack item;
        public int count;
        public final List<Source> sources = new ArrayList<>();
        private Entry(ItemStack item) { this.item = item.copyWithCount(1); }
        private void add(String name, int amount) {
            count += amount;
            for (Source source : sources) if (source.name.equals(name)) { source.count += amount; return; }
            sources.add(new Source(name, amount));
        }
        public CompoundTag save() {
            CompoundTag tag = new CompoundTag(); tag.put("Item", item.save(new CompoundTag())); tag.putInt("Count", count);
            ListTag list = new ListTag(); sources.forEach(source -> {
                CompoundTag s = new CompoundTag(); s.putString("Name", source.name); s.putInt("Count", source.count); list.add(s);
            });
            tag.put("Sources", list); return tag;
        }
    }
    private static final class Source {
        final String name; int count;
        Source(String name, int count) { this.name = name; this.count = count; }
    }
    private static void add(List<Entry> entries, ItemStack stack, String name) {
        if (stack.isEmpty()) return;
        for (Entry entry : entries) if (ItemStack.isSameItemSameTags(entry.item, stack)) {
            entry.add(name, stack.getCount()); return;
        }
        Entry entry = new Entry(stack); entry.add(name, stack.getCount()); entries.add(entry);
    }
    public static List<Entry> contents(ServerPlayer player, List<ContainerBinding> bindings) {
        List<Entry> entries = new ArrayList<>();
        for (ContainerBinding binding : bindings) {
            ServerLevel level = level(player, binding); if (level == null) continue;
            BlockPos max = binding.second == null ? binding.first : binding.second;
            try (RetrievalChunks ignored = new RetrievalChunks(level, binding.first, max)) {
                Target target = valid(level, binding); if (target == null || !permitted(player, target)) continue;
                for (int slot = 0; slot < target.storage.size(); slot++)
                    add(entries, target.storage.get(slot), binding.name);
            }
        }
        entries.sort((a,b) -> a.item.getHoverName().getString().compareToIgnoreCase(b.item.getHoverName().getString()));
        return entries;
    }

    /** Stable real slot mappings, with chunk tickets held only for the life of the menu. */
    public static final class Access implements AutoCloseable {
        private record Segment(ContainerBinding binding, int start, int size) {}
        private record Active(Segment segment, Target target, RetrievalChunks ticket, IItemHandler handler) {}
        private final ServerPlayer player;
        private final List<Segment> segments = new ArrayList<>();
        private final List<Active> active = new ArrayList<>();
        private final Map<Integer, Slot> slots = new HashMap<>();
        private int size;
        private boolean ready;
        private boolean closed;

        public Access(ServerPlayer player, List<ContainerBinding> requested) {
            this.player = player;
            try {
                for (ContainerBinding binding : requested) {
                    ServerLevel level = level(player, binding);
                    if (level == null) continue;
                    if (binding.slots == 0) {
                        try (RetrievalChunks ignored = new RetrievalChunks(level, binding.first,
                                binding.second == null ? binding.first : binding.second)) {
                            Target target = RetrievalContainers.valid(level, binding);
                            if (target == null || !permitted(player, target)) continue;
                            binding.slots = target.storage.size();
                            RetrievalBagData.get(player.server).changed();
                        }
                    }
                    if (binding.slots <= 0 || binding.slots > Integer.MAX_VALUE - size) continue;
                    segments.add(new Segment(binding, size, binding.slots)); size += binding.slots;
                }
                activatePage(0);
            } catch (RuntimeException failure) { close(); throw failure; }
        }
        public int size() { return size; }
        public Slot slot(int index) { return slots.get(index); }
        /** Only this page's source inventories keep chunk tickets alive. */
        public boolean activatePage(int page) {
            if (closed) return false;
            releasePage();
            long first = (long)page * RetrievalBagMenu.PAGE_SIZE, last = first + RetrievalBagMenu.PAGE_SIZE;
            try {
                for (Segment segment : segments) {
                    if (segment.start >= last || (long)segment.start + segment.size <= first) continue;
                    ContainerBinding binding = segment.binding;
                    ServerLevel level = level(player, binding);
                    RetrievalChunks ticket = new RetrievalChunks(level, binding.first,
                            binding.second == null ? binding.first : binding.second);
                    boolean retained = false;
                    try {
                    Target target = RetrievalContainers.valid(level, binding);
                    if (target == null || !permitted(player, target) || target.storage.size() != segment.size) {
                        ticket.close(); continue;
                    }
                    IItemHandler handler = target.storage.handler();
                    Container container = handler == null && target.firstEntity instanceof Container c ? c : null;
                    if (container != null && target.secondEntity instanceof Container other)
                        container = new CompoundContainer(container, other);
                    active.add(new Active(segment, target, ticket, handler));
                    retained = true;
                    for (int i = Math.max(0, (int)(first - segment.start)); i < segment.size && segment.start + i < last; i++)
                        slots.put(segment.start + i, container == null ? new HandlerSlot(handler, i)
                                : containerSlot(player, target.firstEntity, container, i));
                    } finally { if (!retained) ticket.close(); }
                }
                ready = true; return true;
            } catch (RuntimeException failure) { releasePage(); throw failure; }
        }
        public boolean valid() {
            if (closed || !ready) return false;
            for (Active entry : active) {
                entry.ticket.keepAlive();
                Target original = entry.target;
                Target current = RetrievalContainers.valid(original.level, entry.segment.binding);
                if (current == null || current.firstEntity != original.firstEntity || current.secondEntity != original.secondEntity
                        || current.storage.size() != entry.segment.size || !permitted(player, current)) return false;
                if (entry.handler != null && original.firstEntity.getCapability(ForgeCapabilities.ITEM_HANDLER)
                        .resolve().orElse(null) != entry.handler) return false;
            }
            return true;
        }
        public int activeContainers() { return active.size(); }
        private void releasePage() {
            ready = false;
            active.forEach(entry -> entry.ticket.close()); active.clear(); slots.clear();
        }
        public void close() {
            if (closed) return;
            closed = true;
            releasePage();
        }
    }

    /** Remote capability views are extraction-only; never bypass insert/extract rules with a raw setter. */
    private static final class HandlerSlot extends SlotItemHandler {
        private final int handlerIndex;
        HandlerSlot(IItemHandler handler, int index) { super(handler, index, 0, 0); handlerIndex = index; }
        @Override public boolean mayPlace(ItemStack stack) {
            return false;
        }
        @Override public ItemStack getItem() {
            ItemStack current = super.getItem();
            return getItemHandler().extractItem(handlerIndex, current.getCount(), true).copy();
        }
        @Override public void set(ItemStack stack) {
            ItemStack current = getItem();
            if (stack.isEmpty() || ItemStack.isSameItemSameTags(stack, current))
                getItemHandler().extractItem(handlerIndex, Math.max(0, current.getCount() - stack.getCount()), false);
        }
        @Override public void initialize(ItemStack stack) { set(stack); }
        @Override public void setChanged() {
            // The native handler owns dirty marking. This view has no mutable backing ItemStack.
        }
    }
    static int capacity(ServerPlayer player, ItemStack template) {
        int count = 0;
        for (ItemStack slot : player.getInventory().items) {
            if (slot.isEmpty()) count += template.getMaxStackSize();
            else if (ItemStack.isSameItemSameTags(slot, template))
                count += Math.max(0, Math.min(slot.getMaxStackSize(), player.getInventory().getMaxStackSize()) - slot.getCount());
        }
        return count;
    }
    /** Runs on the server thread. Every source slot and player capacity is re-read before transfer. */
    public static int retrieve(ServerPlayer player, List<ContainerBinding> bindings, ItemStack requested, int mode) {
        if (requested.isEmpty()) return 0;
        int remaining = mode == 1 ? 1 : mode == 2 ? Integer.MAX_VALUE : requested.getMaxStackSize();
        int moved = 0;
        for (ContainerBinding binding : bindings) {
            if (remaining <= 0) break;
            ServerLevel level = level(player, binding); if (level == null) continue;
            BlockPos max = binding.second == null ? binding.first : binding.second;
            try (RetrievalChunks ignored = new RetrievalChunks(level, binding.first, max)) {
                Target target = valid(level, binding); if (target == null || !permitted(player, target)) continue;
                for (int slot = 0; slot < target.storage.size() && remaining > 0; slot++) {
                    ItemStack current = target.storage.get(slot);
                    if (current.isEmpty() || !ItemStack.isSameItemSameTags(current, requested)) continue;
                    int amount = Math.min(Math.min(current.getCount(), remaining), capacity(player, current));
                    if (amount <= 0) return moved;
                    ItemStack extracted = target.storage.extract(player, slot, amount);
                    if (extracted.isEmpty()) continue;
                    ItemStack toInsert = extracted.copy();
                    player.getInventory().add(toInsert);
                    if (!toInsert.isEmpty()) player.drop(toInsert, false);
                    moved += extracted.getCount(); remaining -= extracted.getCount();
                }
            }
        }
        player.containerMenu.broadcastChanges(); return moved;
    }
    private RetrievalContainers() {}
}
