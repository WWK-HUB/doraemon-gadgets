package dev.xiaoye.doraemon.throughring;

import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Sole authority for ownership, lifecycle and the one refundable item. Entities never own loot. */
public final class TunnelData extends SavedData {
    public record Tunnel(UUID id, UUID owner, TunnelEnd a, TunnelEnd b, int length, ItemStack item) {
        public TunnelEnd end(boolean second) {return second?b:a;}
        public UUID entityId(boolean second) {return UUID.nameUUIDFromBytes((id+":"+second).getBytes(StandardCharsets.UTF_8));}
    }
    private final Map<UUID,Tunnel> active=new HashMap<>();
    public static TunnelData get(ServerLevel l) {return l.getDataStorage().computeIfAbsent(TunnelData::load,TunnelData::new,"doraemon_gadgets_tunnels");}
    public Tunnel find(UUID id) {return active.get(id);}
    public Collection<Tunnel> all() {return List.copyOf(active.values());}
    public void add(Tunnel t) {active.put(t.id(),t);setDirty();}
    public Tunnel retire(UUID id) {var t=active.remove(id);if(t!=null)setDirty();return t;}
    @Override public CompoundTag save(CompoundTag tag) {
        var list=new ListTag();
        for(var t:active.values()) {
            var n=new CompoundTag();n.putUUID("Id",t.id);n.putUUID("Owner",t.owner);n.put("A",t.a.save());n.put("B",t.b.save());
            n.putInt("Length",t.length);n.put("Item",t.item.save(new CompoundTag()));list.add(n);
        }
        tag.put("Active",list);return tag;
    }
    public static TunnelData load(CompoundTag tag) {
        var data=new TunnelData();
        for(var raw:tag.getList("Active",Tag.TAG_COMPOUND)) {
            var n=(CompoundTag)raw;
            if(!n.hasUUID("Id")||!n.hasUUID("Owner"))continue;
            var item=ItemStack.of(n.getCompound("Item"));item.setCount(1);
            var t=new Tunnel(n.getUUID("Id"),n.getUUID("Owner"),TunnelEnd.load(n.getCompound("A")),TunnelEnd.load(n.getCompound("B")),n.getInt("Length"),item);
            if(t.length<1||t.length>TunnelTuning.MAX_PENETRATION_DEPTH||item.isEmpty()
                    ||!Double.isFinite(t.a.center().lengthSqr())||!Double.isFinite(t.b.center().lengthSqr())
                    ||t.a.normal().getOpposite()!=t.b.normal()
                    ||t.a.center().subtract(t.a.n().scale(t.length)).distanceToSqr(t.b.center())>1e-6)continue;
            data.active.put(t.id,t);
        }
        return data;
    }
}
