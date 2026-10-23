package dev.xiaoye.doraemon.anywheredoor;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.*;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkStatus;
import java.util.*;

/** Operation-scoped tickets. No permanent force-loaded destination chunks. */
public final class DoorChunks implements AutoCloseable {
    private static final TicketType<UUID> TYPE=TicketType.create("doraemon_door",UUID::compareTo,240);
    private final ServerLevel level;
    private final UUID key=UUID.randomUUID();
    private final Set<ChunkPos> chunks=new HashSet<>();
    public DoorChunks(ServerLevel level,BlockPos center,int radius) {
        this.level=level;
        for(int cx=(center.getX()-radius)>>4;cx<=(center.getX()+radius)>>4;cx++)
            for(int cz=(center.getZ()-radius)>>4;cz<=(center.getZ()+radius)>>4;cz++) {
                ChunkPos pos=new ChunkPos(cx,cz);chunks.add(pos);
                level.getChunkSource().addRegionTicket(TYPE,pos,2,key);
                level.getChunkSource().getChunkFuture(cx,cz,ChunkStatus.FULL,true);
            }
    }
    public boolean ready() { return chunks.stream().allMatch(p->level.getChunkSource().getChunkNow(p.x,p.z)!=null&&level.areEntitiesLoaded(p.toLong())); }
    /** Long-lived observation leases must renew the same expiring operation tickets. */
    public void refresh() {chunks.forEach(p->level.getChunkSource().addRegionTicket(TYPE,p,2,key));}
    @Override public void close() { chunks.forEach(p->level.getChunkSource().removeRegionTicket(TYPE,p,2,key)); }
    public static void loadForCleanup(ServerLevel l,BlockPos p) {
        // Cleanup only needs blocks, not entities. Ticket expires even if a mod callback throws.
        l.getChunkSource().addRegionTicket(TYPE,new ChunkPos(p),0,UUID.randomUUID());
        l.getChunk(p.getX()>>4,p.getZ()>>4);
    }
}
