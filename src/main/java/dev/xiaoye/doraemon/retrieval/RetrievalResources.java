package dev.xiaoye.doraemon.retrieval;

import dev.xiaoye.doraemon.retrieval.RetrievalBagData.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.*;

/** A live catalogue of identities and source addresses, never a second inventory. */
public final class RetrievalResources implements AutoCloseable {
    private record Loading(RetrievalChunks ticket, long deadline) {}
    private record Source(UUID binding, String name, int priority, int slot, BlockPos pos, UUID entity,
                          long count) {}
    public static final class Entry {
        public final String kind;
        public final ItemStack icon;
        public final String fluid;
        public final UUID entity;
        public long count;
        private String status = "NORMAL";
        private final List<Source> sources = new ArrayList<>();
        private Entry(String kind, ItemStack icon, String fluid, UUID entity) {
            this.kind = kind; this.icon = icon.copyWithCount(1); this.fluid = fluid; this.entity = entity;
        }
        public CompoundTag save(Bag bag) {
            CompoundTag row = new CompoundTag(); row.putString("Kind", kind);
            row.put("Item", icon.save(new CompoundTag())); row.putLong("Count", count);
            if (!fluid.isEmpty()) row.putString("Fluid", fluid);
            if (entity != null) {
                row.putUUID("EntityBinding", entity);
                EntityBinding binding = bag.entity(entity);
                if (binding != null) { CompoundTag info = binding.summary(); info.putString("Status", status); row.put("EntityInfo", info); }
            }
            ListTag list = new ListTag();
            Map<UUID, CompoundTag> totals = new LinkedHashMap<>();
            for (Source source : sources) {
                CompoundTag total = totals.computeIfAbsent(source.binding, id -> {
                    CompoundTag t = new CompoundTag(); t.putUUID("Id", id); t.putString("Name", source.name); return t;
                });
                total.putLong("Count", total.getLong("Count") + source.count);
            }
            totals.values().forEach(list::add); row.put("Sources", list); return row;
        }
        public UUID firstSource() { return sources.isEmpty() ? null : sources.get(0).binding; }
    }
    private final ServerPlayer player;
    private final UUID bagId;
    private final Map<UUID, Loading> loading = new HashMap<>();
    private final Map<UUID, String> statuses = new HashMap<>();
    private boolean closed;
    public RetrievalResources(ServerPlayer player, UUID bag) { this.player = player; this.bagId = bag; }
    public String status(UUID id) { return statuses.getOrDefault(id, "UNLOADED"); }
    private static void add(List<Entry> entries, String kind, ItemStack item, String fluid, Source source) {
        if (item.isEmpty()) return;
        Entry entry = entries.stream().filter(e -> e.kind.equals(kind) && e.fluid.equals(fluid)
                && ItemStack.isSameItemSameTags(e.icon, item)).findFirst().orElse(null);
        if (entry == null) { entry = new Entry(kind, item, fluid, null); entries.add(entry); }
        entry.sources.add(source); entry.count += source.count;
    }
    /** Opening and explicit refresh load on demand; periodic refresh reads already-loaded chunks. */
    public List<Entry> scan(boolean load) {
        return scan(load, null);
    }
    public List<Entry> scan(boolean load, UUID onlySource) {
        List<Entry> result = new ArrayList<>();
        if (closed) return result;
        Bag bag = RetrievalBagData.get(player.server).bag(bagId);
        if (onlySource == null) statuses.clear();
        Set<String> containers = new HashSet<>(), blocks = new HashSet<>();
        Set<UUID> drops = new HashSet<>(), entities = new HashSet<>();
        for (ContainerBinding binding : bag.containers) {
            if (onlySource != null && !onlySource.equals(binding.id)) continue;
            String key = binding.dimension + ":" + binding.first + ":" + binding.identity;
            if (!containers.add(key)) { statuses.put(binding.id, "DUPLICATE"); continue; }
            ServerLevel level = player.server.getLevel(net.minecraft.resources.ResourceKey.create(
                    net.minecraft.core.registries.Registries.DIMENSION, binding.dimension));
            if (!load && (level == null || !level.hasChunkAt(binding.first)
                    || binding.second != null && !level.hasChunkAt(binding.second))) {
                statuses.put(binding.id, "UNLOADED"); continue;
            }
            String status = RetrievalContainers.visit(player, binding, (slot, stack) ->
                    add(result, "ITEM", stack, "", new Source(binding.id, binding.name, 0, slot, null, null, stack.getCount())));
            statuses.put(binding.id, status);
        }
        for (AreaBinding area : bag.areas) {
            if (onlySource != null && !onlySource.equals(area.id)) continue;
            ServerLevel level = RetrievalAreas.level(player, area);
            if (level == null || !RetrievalAreas.validSize(area.min, area.max)) { statuses.put(area.id, "INVALID"); continue; }
            if (!player.isAlive() || player.isSpectator() || !player.getAbilities().mayBuild) { statuses.put(area.id, "DENIED"); continue; }
            Loading pending = loading.get(area.id);
            if (pending == null && load) {
                pending = new Loading(new RetrievalChunks(level, area.min, area.max), level.getGameTime() + 100);
                loading.put(area.id, pending);
            }
            if (!level.hasChunksAt(area.min, area.max)) { statuses.put(area.id, "UNLOADED"); continue; }
            boolean ready = pending == null ? level.areEntitiesLoaded(new net.minecraft.world.level.ChunkPos(area.min).toLong())
                    && level.areEntitiesLoaded(new net.minecraft.world.level.ChunkPos(area.max).toLong()) : pending.ticket.entitiesReady();
            statuses.put(area.id, ready ? "NORMAL" : "LOADING");
            for (BlockPos mutable : BlockPos.betweenClosed(area.min, area.max)) {
                BlockPos pos = mutable.immutable();
                if (!level.mayInteract(player, pos) || !blocks.add(area.dimension + ":" + pos.asLong())) continue;
                BlockState state = level.getBlockState(pos);
                String fluid = RetrievalAreas.sourceAt(level, pos);
                if (!fluid.isEmpty()) add(result, "FLUID", RetrievalAreas.fluidIcon(fluid),
                        fluid, new Source(area.id, area.name, 3, 0, pos, null, 1));
                if (RetrievalAreas.canRetrieve(level, pos, state)) add(result, "ITEM", new ItemStack(state.getBlock()), "",
                        new Source(area.id, area.name, 2, 0, pos, null, RetrievalAreas.itemCount(state)));
            }
            if (ready) for (ItemEntity drop : level.getEntitiesOfClass(ItemEntity.class, bounds(area))) {
                if (!canTakeDrop(player, level, drop, area) || !drops.add(drop.getUUID())) continue;
                add(result, "ITEM", drop.getItem(), "", new Source(area.id, area.name, 1, 0, null, drop.getUUID(), drop.getItem().getCount()));
            }
            if (pending != null && (ready || level.getGameTime() >= pending.deadline)) {
                pending.ticket.close(); loading.remove(area.id);
            } else if (pending != null) pending.ticket.keepAlive();
        }
        loading.entrySet().removeIf(e -> {
            if (bag.area(e.getKey()) != null) return false;
            e.getValue().ticket.close(); return true;
        });
        for (EntityBinding binding : bag.entities) {
            if (onlySource != null && !onlySource.equals(binding.id)) continue;
            if (!entities.add(binding.entityId)) continue;
            String status = RetrievalEntities.status(player, binding);
            statuses.put(binding.id, status);
            var type = ForgeRegistries.ENTITY_TYPES.getValue(binding.type);
            var egg = type == null ? null : SpawnEggItem.byId(type);
            Entry entry = new Entry("ENTITY", new ItemStack(egg == null ? Items.LEAD : egg), "", binding.id);
            entry.status = status;
            entry.count = 1; entry.sources.add(new Source(binding.id, binding.name, 4, 0, null, binding.entityId, 1));
            result.add(entry);
        }
        result.sort(Comparator.comparing((Entry e) -> e.kind).thenComparing(e -> e.icon.getItem().toString())
                .thenComparing(e -> e.entity == null ? "" : e.entity.toString())
                .thenComparing(e -> e.icon.getTag() == null ? "" : e.icon.getTag().toString()));
        return result;
    }
    private static AABB bounds(AreaBinding area) { return new AABB(area.min, area.max.offset(1, 1, 1)); }
    private static boolean canTakeDrop(ServerPlayer player, ServerLevel level, ItemEntity drop, AreaBinding area) {
        return drop.isAlive() && !drop.getItem().isEmpty() && bounds(area).contains(drop.position())
                && level.mayInteract(player, drop.blockPosition()) && !drop.hasPickUpDelay()
                && (drop.getOwner() == null || drop.getOwner().equals(player.getUUID()));
    }
    public static List<Entry> filter(List<Entry> entries, UUID source, String query, Bag bag) {
        return filter(entries, source, query, bag, Set.of());
    }
    public static List<Entry> filter(List<Entry> entries, UUID source, String query, Bag bag, Set<String> localizedMatches) {
        String search = query.strip().toLowerCase(Locale.ROOT);
        List<Entry> result = new ArrayList<>();
        for (Entry original : entries) {
            String name = original.entity == null ? original.icon.getHoverName().getString() : bag.entity(original.entity).name;
            if (!search.isEmpty() && !name.toLowerCase(Locale.ROOT).contains(search)
                    && !original.icon.getItem().toString().toLowerCase(Locale.ROOT).contains(search)
                    && !localizedMatches.contains(ForgeRegistries.ITEMS.getKey(original.icon.getItem()).toString())
                    && (original.entity == null || !localizedMatches.contains(bag.entity(original.entity).type.toString()))) continue;
            Entry entry = new Entry(original.kind, original.icon, original.fluid, original.entity);
            entry.status = original.status;
            for (Source origin : original.sources) if (source == null || source.equals(origin.binding)) {
                entry.sources.add(origin); entry.count += origin.count;
            }
            if (entry.count > 0) result.add(entry);
        }
        return result;
    }
    /** Limited to one real stack. Addresses are revalidated; snapshot counts are never trusted. */
    public ItemStack extract(Entry entry, int amount) {
        if (closed || !entry.kind.equals("ITEM") || amount <= 0 || !RetrievalBagService.holds(player, bagId)) return ItemStack.EMPTY;
        Bag bag = RetrievalBagData.get(player.server).bag(bagId);
        int limit = Math.min(amount, entry.icon.getMaxStackSize());
        ItemStack result = entry.icon.copyWithCount(0);
        List<Source> ordered = entry.sources.stream().sorted(Comparator.comparingInt(Source::priority)).toList();
        for (Source origin : ordered) {
            int remaining = limit - result.getCount(); if (remaining <= 0) break;
            ItemStack taken = ItemStack.EMPTY;
            if (origin.priority == 0) {
                ContainerBinding binding = bag.container(origin.binding);
                if (binding != null) taken = RetrievalContainers.extract(player, binding, origin.slot, entry.icon, remaining);
            } else {
                AreaBinding area = bag.area(origin.binding);
                ServerLevel level = area == null ? null : RetrievalAreas.level(player, area);
                if (level == null || !RetrievalAreas.validSize(area.min, area.max)) continue;
                if (origin.priority == 2) taken = RetrievalAreas.extractBlock(player, area, origin.pos, entry.icon, remaining);
                else {
                    try (RetrievalChunks ignored = new RetrievalChunks(level, area.min, area.max)) {
                        Entity found = level.getEntity(origin.entity);
                        if (found instanceof ItemEntity drop && canTakeDrop(player, level, drop, area)
                                && ItemStack.isSameItemSameTags(drop.getItem(), entry.icon)) {
                            int count = Math.min(remaining, drop.getItem().getCount());
                            taken = drop.getItem().copyWithCount(count);
                            ItemStack left = drop.getItem().copy(); left.shrink(count);
                            if (left.isEmpty()) drop.discard(); else drop.setItem(left);
                        }
                    }
                }
            }
            if (!taken.isEmpty()) { if (result.isEmpty()) result = taken.copy(); else result.grow(taken.getCount()); }
        }
        return result;
    }
    @Override public void close() {
        closed = true; loading.values().forEach(l -> l.ticket.close()); loading.clear();
    }
}
