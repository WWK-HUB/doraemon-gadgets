package dev.xiaoye.doraemon.retrieval;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/** Region tickets last only for the operation; they never mark chunks as forced. */
public final class RetrievalChunks implements AutoCloseable {
    private static final TicketType<UUID> TYPE = TicketType.create("doraemon_retrieval", UUID::compareTo, 100);
    private final ServerLevel level;
    private final UUID token = UUID.randomUUID();
    private final List<ChunkPos> positions = new ArrayList<>();

    public RetrievalChunks(ServerLevel level, BlockPos min, BlockPos max) {
        this.level = level;
        for (int x = min.getX() >> 4; x <= max.getX() >> 4; x++)
            for (int z = min.getZ() >> 4; z <= max.getZ() >> 4; z++) {
                ChunkPos pos = new ChunkPos(x, z); positions.add(pos);
                level.getChunkSource().addRegionTicket(TYPE, pos, 2, token);
                level.getChunk(x, z);
            }
    }
    public boolean entitiesReady() {
        return positions.stream().allMatch(p -> level.areEntitiesLoaded(p.toLong()));
    }
    /** A container menu can outlive the ticket's five-second expiry. */
    public void keepAlive() {
        for (ChunkPos pos : positions) level.getChunkSource().addRegionTicket(TYPE, pos, 2, token);
    }
    @Override public void close() {
        for (ChunkPos pos : positions) level.getChunkSource().removeRegionTicket(TYPE, pos, 2, token);
        positions.clear();
    }
}
