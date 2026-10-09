package dev.xiaoye.doraemon.anywheredoor;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import java.util.*;

/** Authoritative link ledger. Retired IDs are retained to reject stale chunk/BE copies. */
public final class DoorLinkData extends SavedData {
    public record End(ResourceLocation dimension, BlockPos pos, UUID doorId) {
        public boolean matches(AnywhereDoorBlockEntity d) {
            return d != null && d.getLevel() != null && doorId.equals(d.doorId) && pos.equals(d.getBlockPos())
                    && dimension.equals(d.getLevel().dimension().location());
        }
        CompoundTag save() { CompoundTag t=new CompoundTag();t.putString("Dimension",dimension.toString());t.putLong("Pos",pos.asLong());t.putUUID("DoorId",doorId);return t; }
        static End load(CompoundTag t) {
            ResourceLocation dim=ResourceLocation.tryParse(t.getString("Dimension"));
            return dim==null||!t.hasUUID("DoorId")?null:new End(dim,BlockPos.of(t.getLong("Pos")),t.getUUID("DoorId"));
        }
        public static End of(AnywhereDoorBlockEntity d) { return new End(d.getLevel().dimension().location(),d.getBlockPos(),d.doorId); }
    }
    public record Link(UUID id, End a, End b) {
        public End other(AnywhereDoorBlockEntity d) { return a.matches(d)?b:b.matches(d)?a:null; }
    }
    private final Map<UUID,Link> active=new HashMap<>();
    private final Set<UUID> retired=new HashSet<>();
    public static DoorLinkData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(DoorLinkData::load,DoorLinkData::new,"doraemon_gadgets_door_links");
    }
    public Link find(UUID id) { return id==null?null:active.get(id); }
    public boolean isRetired(UUID id) { return retired.contains(id); }
    public Link create(AnywhereDoorBlockEntity a,AnywhereDoorBlockEntity b) {
        if(a.pairId!=null||b.pairId!=null||a==b||a.getLevel()==null||b.getLevel()==null
                || a.getLevel().getServer()!=b.getLevel().getServer()) throw new IllegalArgumentException("Invalid pair endpoints");
        Link link=new Link(UUID.randomUUID(),End.of(a),End.of(b));active.put(link.id,link);setDirty();return link;
    }
    public void retire(UUID id) { if(id!=null) { active.remove(id);retired.add(id);setDirty(); } }
    @Override public CompoundTag save(CompoundTag t) {
        ListTag links=new ListTag(),dead=new ListTag();
        active.values().forEach(l->{CompoundTag n=new CompoundTag();n.putUUID("Id",l.id);n.put("A",l.a.save());n.put("B",l.b.save());links.add(n);});
        retired.forEach(id->{CompoundTag n=new CompoundTag();n.putUUID("Id",id);dead.add(n);});
        t.putInt("Version",1);t.put("Active",links);t.put("Retired",dead);return t;
    }
    public static DoorLinkData load(CompoundTag t) {
        DoorLinkData d=new DoorLinkData();
        for(Tag entry:t.getList("Retired",Tag.TAG_COMPOUND)) {CompoundTag n=(CompoundTag)entry;if(n.hasUUID("Id")) d.retired.add(n.getUUID("Id"));}
        for(Tag entry:t.getList("Active",Tag.TAG_COMPOUND)) {
            CompoundTag n=(CompoundTag)entry;End a=End.load(n.getCompound("A")),b=End.load(n.getCompound("B"));
            if(n.hasUUID("Id")&&a!=null&&b!=null&&!d.retired.contains(n.getUUID("Id")))
                d.active.put(n.getUUID("Id"),new Link(n.getUUID("Id"),a,b));
        }
        return d;
    }
}
