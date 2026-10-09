package dev.xiaoye.doraemon.anywheredoor;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import java.util.UUID;

public record Waypoint(UUID id, UUID creator, String name, String note, ResourceLocation dimension,
                       BlockPos pos, long createdAt, Direction facing) {
    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putUUID("Id", id); t.putUUID("Creator", creator); t.putString("Name", name); t.putString("Note", note);
        t.putString("Dimension", dimension.toString()); t.putLong("Pos", pos.asLong());
        t.putLong("CreatedAt", createdAt); t.putString("Facing", facing.getName());
        return t;
    }
    public static Waypoint load(CompoundTag t) {
        ResourceLocation dimension = ResourceLocation.tryParse(t.getString("Dimension"));
        Direction facing = Direction.byName(t.getString("Facing"));
        if (!t.hasUUID("Id") || !t.hasUUID("Creator") || dimension == null) return null;
        if (facing == null || !facing.getAxis().isHorizontal()) facing = Direction.NORTH;
        return new Waypoint(t.getUUID("Id"), t.getUUID("Creator"), WaypointData.clean(t.getString("Name"), 64),
                WaypointData.clean(t.getString("Note"), 256), dimension, BlockPos.of(t.getLong("Pos")), t.getLong("CreatedAt"), facing);
    }
}
