package dev.xiaoye.doraemon.orchestra;

import net.minecraft.nbt.CompoundTag;

public record TrackMetadata(long id, String name, String artist, int durationSeconds) {
    public TrackMetadata {
        name = name == null ? "" : name.replaceAll("[\\p{Cntrl}]", " ").strip();
        artist = artist == null ? "" : artist.replaceAll("[\\p{Cntrl}]", " ").strip();
    }

    public boolean valid() {
        return id > 0 && name.length() > 0 && name.length() <= 120
                && artist.length() <= 120 && durationSeconds >= 1 && durationSeconds <= 7200;
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putLong("Id", id); tag.putString("Name", name);
        tag.putString("Artist", artist); tag.putInt("Duration", durationSeconds);
        return tag;
    }

    public static TrackMetadata load(CompoundTag tag) {
        TrackMetadata track = new TrackMetadata(tag.getLong("Id"), tag.getString("Name"),
                tag.getString("Artist"), tag.getInt("Duration"));
        return track.valid() ? track : null;
    }
}
