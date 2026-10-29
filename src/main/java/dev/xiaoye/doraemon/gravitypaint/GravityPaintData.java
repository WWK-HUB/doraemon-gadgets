package dev.xiaoye.doraemon.gravitypaint;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraft.world.level.saveddata.SavedData;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * 重力油漆的世界数据：按「区块 → (BlockPos → 6 面位掩码)」保存，随世界存档。
 *
 * <p>每个维度各有一份（SavedData 本身按维度划分），查询是常数时间：先取区块桶，再取方块键。</p>
 */
public final class GravityPaintData extends SavedData {
    /** 位掩码上限：六个面各一位。 */
    public static final int ALL_FACES = 0x3F;
    private static final String NAME = "doraemon_gadgets_gravity_paint";
    /** chunkPos -> (blockPos -> face mask)。 */
    private final Map<Long, Map<Long, Integer>> chunks = new HashMap<>();
    /** 新刷漆记录所属的原方块类型；换成另一种完整方块后也不继承旧油漆。 */
    private final Map<Long, String> blockIds = new HashMap<>();
    private final java.util.LinkedHashSet<Long> inspections = new java.util.LinkedHashSet<>();

    public static GravityPaintData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(GravityPaintData::load, GravityPaintData::new, NAME);
    }

    public static int bit(Direction face) { return 1 << face.ordinal(); }

    public int mask(BlockPos pos) {
        Map<Long, Integer> chunk = chunks.get(ChunkPos.asLong(pos));
        return chunk == null ? 0 : chunk.getOrDefault(pos.asLong(), 0);
    }

    public boolean isPainted(BlockPos pos, Direction face) {
        return (mask(pos) & bit(face)) != 0;
    }

    /** 写入或清除单个面，返回是否有实际变化。 */
    public boolean setFace(BlockPos pos, Direction face, boolean painted) {
        long chunkKey = ChunkPos.asLong(pos);
        long posKey = pos.asLong();
        Map<Long, Integer> chunk = chunks.get(chunkKey);
        int current = chunk == null ? 0 : chunk.getOrDefault(posKey, 0);
        int updated = painted ? current | bit(face) : current & ~bit(face);
        if (updated == current) return false;
        if (updated == 0) {
            inspections.remove(posKey);
            blockIds.remove(posKey);
            if (chunk != null) {
                chunk.remove(posKey);
                if (chunk.isEmpty()) chunks.remove(chunkKey);
            }
        } else {
            if (chunk == null) {
                chunk = new HashMap<>();
                chunks.put(chunkKey, chunk);
            }
            chunk.put(posKey, updated);
            inspections.add(posKey);
        }
        setDirty();
        return true;
    }

    public boolean setFace(BlockPos pos, Direction face, boolean painted, BlockState blockState) {
        boolean changed = setFace(pos, face, painted);
        if (painted && changed) {
            ResourceLocation id = ForgeRegistries.BLOCKS.getKey(blockState.getBlock());
            if (id != null) blockIds.put(pos.asLong(), id.toString());
        }
        return changed;
    }

    public boolean matchesBlock(BlockPos pos, BlockState state) {
        String original = blockIds.get(pos.asLong());
        if (original == null) return true; // 兼容此字段加入前已经保存的世界。
        ResourceLocation current = ForgeRegistries.BLOCKS.getKey(state.getBlock());
        return current != null && original.equals(current.toString());
    }

    /** 清除一个方块上的所有面，返回清除前的掩码。 */
    public int clearBlock(BlockPos pos) {
        Map<Long, Integer> chunk = chunks.get(ChunkPos.asLong(pos));
        if (chunk == null) return 0;
        Integer removed = chunk.remove(pos.asLong());
        if (removed == null) return 0;
        blockIds.remove(pos.asLong());
        inspections.remove(pos.asLong());
        if (chunk.isEmpty()) chunks.remove(ChunkPos.asLong(pos));
        setDirty();
        return removed;
    }

    /** 区块内的全部油漆面，键为 BlockPos.asLong。 */
    public Map<Long, Integer> inChunk(long chunkKey) {
        Map<Long, Integer> chunk = chunks.get(chunkKey);
        return chunk == null ? Collections.emptyMap() : Collections.unmodifiableMap(chunk);
    }

    public boolean isEmpty() { return chunks.isEmpty(); }

    public boolean hasPaintInChunk(long chunkKey) { return chunks.containsKey(chunkKey); }

    /** Rotate at most the caller's budget, without copying the world's paint map. */
    public BlockPos nextInspection() {
        if (inspections.isEmpty()) return null;
        long key = inspections.iterator().next();
        inspections.remove(key); inspections.add(key);
        return BlockPos.of(key);
    }
    public int paintedBlocks() { return inspections.size(); }

    /** 只读遍历视图（区块 → 方块 → 掩码），用于周期清理与区块同步。 */
    public Map<Long, Map<Long, Integer>> chunkView() { return Collections.unmodifiableMap(chunks); }

    @Override public CompoundTag save(CompoundTag tag) {
        int size = chunks.values().stream().mapToInt(Map::size).sum();
        long[] entries = new long[size * 2];
        int index = 0;
        for (Map.Entry<Long, Map<Long, Integer>> chunk : chunks.entrySet()) {
            for (Map.Entry<Long, Integer> face : chunk.getValue().entrySet()) {
                entries[index++] = face.getKey();
                entries[index++] = face.getValue();
            }
        }
        tag.put("Faces", new LongArrayTag(entries));
        ListTag blocks = new ListTag();
        for (Map.Entry<Long, String> block : blockIds.entrySet()) {
            CompoundTag record = new CompoundTag();
            record.putLong("Pos", block.getKey());
            record.putString("Block", block.getValue());
            blocks.add(record);
        }
        tag.put("Blocks", blocks);
        return tag;
    }

    public static GravityPaintData load(CompoundTag tag) {
        GravityPaintData data = new GravityPaintData();
        long[] entries = tag.getLongArray("Faces");
        for (int i = 0; i + 1 < entries.length; i += 2) {
            int mask = (int) entries[i + 1] & ALL_FACES;
            if (mask == 0) continue;
            BlockPos pos = BlockPos.of(entries[i]);
            data.chunks.computeIfAbsent(ChunkPos.asLong(pos), key -> new HashMap<>()).put(entries[i], mask);
            data.inspections.add(entries[i]);
        }
        ListTag blocks = tag.getList("Blocks", 10);
        for (int i = 0; i < blocks.size(); i++) {
            CompoundTag record = blocks.getCompound(i);
            long key = record.getLong("Pos");
            if (data.mask(BlockPos.of(key)) != 0) data.blockIds.put(key, record.getString("Block"));
        }
        return data;
    }
}
