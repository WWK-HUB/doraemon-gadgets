package dev.xiaoye.doraemon.anywheredoor;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import java.util.*;

/** All dimensions share overworld SavedData; every lookup requires the authenticated owner. */
public final class WaypointData extends SavedData {
    public static final int MAX_PER_PLAYER = 512;
    private final Map<UUID, Map<UUID, Waypoint>> players = new HashMap<>();
    public static WaypointData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(WaypointData::load, WaypointData::new, "doraemon_gadgets_waypoints");
    }
    public List<Waypoint> list(UUID owner) { return List.copyOf(players.getOrDefault(owner, Map.of()).values()); }
    public Waypoint find(UUID owner, UUID id) { return owner == null || id == null ? null : players.getOrDefault(owner, Map.of()).get(id); }
    public Waypoint create(UUID owner, String name, String note, ResourceLocation dim, BlockPos pos, Direction facing) {
        name = clean(name, 64); note = clean(note, 256);
        if (name.isBlank() || list(owner).size() >= MAX_PER_PLAYER) return null;
        Waypoint w = new Waypoint(UUID.randomUUID(), owner, name, note, dim, pos.immutable(), System.currentTimeMillis(), facing);
        players.computeIfAbsent(owner, k -> new HashMap<>()).put(w.id(), w); setDirty(); return w;
    }
    public boolean edit(UUID owner, UUID id, String name, String note) {
        Waypoint w = find(owner, id); name = clean(name, 64);
        if (w == null || name.isBlank()) return false;
        players.get(owner).put(id, new Waypoint(id, owner, name, clean(note, 256), w.dimension(), w.pos(), w.createdAt(), w.facing()));
        setDirty(); return true;
    }
    public boolean delete(UUID owner, UUID id) {
        if (find(owner, id) == null) return false;
        players.get(owner).remove(id); setDirty(); return true;
    }
    public static String clean(String text, int max) {
        StringBuilder result = new StringBuilder();
        text.codePoints().filter(c -> !Character.isISOControl(c) && c != 167).limit(max).forEach(result::appendCodePoint);
        // Bound UTF-16 as well as codepoints for FriendlyByteBuf's string limits.
        String value = result.toString().strip();
        if (value.length() <= max) return value;
        int end = Character.isHighSurrogate(value.charAt(max - 1)) ? max - 1 : max;
        return value.substring(0, end);
    }
    @Override public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag(); players.values().forEach(m -> m.values().forEach(w -> list.add(w.save())));
        tag.putInt("Version", 1); tag.put("Waypoints", list); return tag;
    }
    public static WaypointData load(CompoundTag tag) {
        WaypointData data = new WaypointData();
        for (Tag entry : tag.getList("Waypoints", Tag.TAG_COMPOUND)) {
            Waypoint w = Waypoint.load((CompoundTag) entry);
            if (w != null) data.players.computeIfAbsent(w.creator(), k -> new HashMap<>()).put(w.id(), w);
        }
        return data;
    }
}
