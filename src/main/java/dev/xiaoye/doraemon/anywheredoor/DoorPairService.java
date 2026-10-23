package dev.xiaoye.doraemon.anywheredoor;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import java.util.Objects;
import java.util.UUID;

/** Called on the server thread only. Retire first, then delete the exact matching peer without loot. */
public final class DoorPairService {
    public static void connect(AnywhereDoorBlockEntity a,AnywhereDoorBlockEntity b) {
        var l=(ServerLevel)a.getLevel(); var link=DoorLinkData.get(l.getServer()).create(a,b);
        apply(a,link.id(),link.b());apply(b,link.id(),link.a());
    }
    private static void apply(AnywhereDoorBlockEntity d,UUID id,DoorLinkData.End peer) {
        d.pairId=id;d.peerDimension=peer.dimension().toString();d.peerPos=peer.pos();d.setChanged();
        setOpen(d,true);
    }
    public static void setOpen(AnywhereDoorBlockEntity d,boolean open) {
        if(d.getLevel()==null||d.isRemoved())return;
        for(var pos:java.util.List.of(d.getBlockPos(),d.getBlockPos().above())) {
            var state=d.getLevel().getBlockState(pos);
            if(state.getBlock() instanceof AnywhereDoorBlock&&state.getValue(AnywhereDoorBlock.OPEN)!=open)
                d.getLevel().setBlock(pos,state.setValue(AnywhereDoorBlock.OPEN,open),3);
        }
    }
    public static boolean matches(AnywhereDoorBlockEntity source,AnywhereDoorBlockEntity peer) {
        if(source.pairId==null||peer==null||!source.pairId.equals(peer.pairId)||source.getLevel()==null||peer.getLevel()==null
                || source.getLevel().getServer()!=peer.getLevel().getServer()) return false;
        var ledger=DoorLinkData.get(((ServerLevel)source.getLevel()).getServer());var link=ledger.find(source.pairId);
        var end=link==null?null:link.other(source);var reverse=link==null?null:link.other(peer);
        return end!=null&&end.matches(peer)&&reverse!=null&&reverse.matches(source)
                &&Objects.equals(source.peerPos,peer.getBlockPos())&&Objects.equals(peer.peerPos,source.getBlockPos())
                &&source.peerDimension.equals(peer.getLevel().dimension().location().toString())
                &&peer.peerDimension.equals(source.getLevel().dimension().location().toString())
                &&AnywhereDoorBlock.complete(source.getLevel(),source.getBlockPos())&&AnywhereDoorBlock.complete(peer.getLevel(),peer.getBlockPos());
    }
    public static void removed(AnywhereDoorBlockEntity source) {
        if(source.suppressDrop||source.pairId==null||!(source.getLevel() instanceof ServerLevel l)) return;
        var ledger=DoorLinkData.get(l.getServer());var link=ledger.find(source.pairId);
        if(link==null) { if(ledger.isRetired(source.pairId)) source.suppressDrop=true; return; }
        var other=link.other(source);
        if(other==null) { source.suppressDrop=true;return; } // Copied BE identity does not own this link.
        source.refundOnRemoval=true;
        UUID pair=source.pairId;ledger.retire(pair);
        ServerLevel remote=l.getServer().getLevel(ResourceKey.create(Registries.DIMENSION,other.dimension()));
        if(remote==null) return; // Retired ID remains durable; a returning dimension cannot resurrect the peer.
        DoorChunks.loadForCleanup(remote,other.pos());
        var peer=AnywhereDoorBlock.at(remote,other.pos());
        if(other.matches(peer)&&pair.equals(peer.pairId)) erase(peer);
    }
    public static void erase(AnywhereDoorBlockEntity d) {
        d.suppressDrop=true;d.clearPair();
        if(d.getLevel()==null||d.getLevel().getBlockEntity(d.getBlockPos())!=d) return;
        // No destroyBlock, popResource, loot table or item spawn on the synchronized endpoint.
        d.getLevel().setBlock(d.getBlockPos(),Blocks.AIR.defaultBlockState(),3);
    }
    public static void broken(AnywhereDoorBlockEntity d) {
        removed(d);d.clearPair(); // Keep a single recoverable source, cancel this attempted trip.
    }
    public static void validate(ServerLevel l,BlockPos pos,AnywhereDoorBlockEntity d) {
        if(d.pairId==null) return;
        var ledger=DoorLinkData.get(l.getServer());var link=ledger.find(d.pairId);
        if(ledger.isRetired(d.pairId)) {erase(d);return;}
        if(link==null) {d.clearPair();return;}
        setOpen(d,true);
        var other=link.other(d);
        if(other==null) {erase(d);return;}
        // Do not keep distant chunks loaded just to poll. Use/cleanup explicitly loads them.
        ServerLevel remote=l.getServer().getLevel(ResourceKey.create(Registries.DIMENSION,other.dimension()));
        if(remote!=null&&remote.hasChunkAt(other.pos())) {
            var peer=AnywhereDoorBlock.at(remote,other.pos());
            if(!matches(d,peer)) broken(d);
        }
    }
    private DoorPairService() {}
}
