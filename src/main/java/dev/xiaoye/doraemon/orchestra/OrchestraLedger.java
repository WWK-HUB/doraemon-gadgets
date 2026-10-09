package dev.xiaoye.doraemon.orchestra;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Keeps a single live location for each pet even if its old chunk is unloaded. */
public final class OrchestraLedger extends SavedData {
    public record Entry(UUID owner, ResourceLocation dimension, CompoundTag configuration, boolean playing, boolean following) {}
    private final Map<UUID, Entry> active = new HashMap<>();
    private final Set<UUID> retired = new HashSet<>();

    public static OrchestraLedger get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(OrchestraLedger::load,
                OrchestraLedger::new, "doraemon_gadgets_orchestras");
    }

    public Entry find(UUID id) { return active.get(id); }
    public boolean retired(UUID id) { return retired.contains(id); }
    public Map<UUID, Entry> owned(UUID owner) {
        Map<UUID, Entry> result = new HashMap<>();
        active.forEach((id, entry) -> { if (owner.equals(entry.owner())) result.put(id, entry); });
        return result;
    }
    public void register(OrchestraEntity entity) { update(entity); }
    public void update(OrchestraEntity entity) {
        if (retired.contains(entity.getUUID())) return;
        Entry previous = active.get(entity.getUUID());
        if (previous != null && !previous.dimension().equals(entity.level().dimension().location())) return;
        active.put(entity.getUUID(), new Entry(entity.owner(), entity.level().dimension().location(),
                entity.saveConfiguration(), entity.isPerforming(), entity.isFollowing()));
        setDirty();
    }
    public void move(UUID id, Entry entry, ResourceLocation dimension) {
        if (retired.contains(id)) return;
        active.put(id, new Entry(entry.owner(), dimension, entry.configuration().copy(), entry.playing(), entry.following()));
        setDirty();
    }
    public void retire(UUID id) { active.remove(id); retired.add(id); setDirty(); }

    @Override public CompoundTag save(CompoundTag tag) {
        ListTag entries = new ListTag(), dead = new ListTag();
        active.forEach((id, entry) -> {
            CompoundTag t = new CompoundTag(); t.putUUID("Id", id); t.putUUID("Owner", entry.owner());
            t.putString("Dimension", entry.dimension().toString()); t.put("Configuration", entry.configuration().copy());
            t.putBoolean("Playing", entry.playing()); t.putBoolean("Following", entry.following()); entries.add(t);
        });
        retired.forEach(id -> { CompoundTag t = new CompoundTag(); t.putUUID("Id", id); dead.add(t); });
        tag.put("Active", entries); tag.put("Retired", dead); return tag;
    }
    public static OrchestraLedger load(CompoundTag tag) {
        OrchestraLedger data = new OrchestraLedger();
        for (Tag t : tag.getList("Retired", Tag.TAG_COMPOUND)) {
            CompoundTag n = (CompoundTag) t; if (n.hasUUID("Id")) data.retired.add(n.getUUID("Id"));
        }
        for (Tag t : tag.getList("Active", Tag.TAG_COMPOUND)) {
            CompoundTag n = (CompoundTag) t;
            ResourceLocation dimension = ResourceLocation.tryParse(n.getString("Dimension"));
            if (n.hasUUID("Id") && n.hasUUID("Owner") && dimension != null && !data.retired.contains(n.getUUID("Id")))
                data.active.put(n.getUUID("Id"), new Entry(n.getUUID("Owner"), dimension,
                        n.getCompound("Configuration"), n.getBoolean("Playing"), n.getBoolean("Following")));
        }
        return data;
    }
}
