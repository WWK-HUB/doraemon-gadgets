package dev.xiaoye.doraemon.gravitypaint;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * 客户端持有的油漆副本：服务端数据是唯一权威，这里只用于渲染和本地预测。
 *
 * <p>结构和服务端一致（区块 → 方块 → 面掩码），随区块监听被服务端逐块填充与清理，
 * 因此专用服务器加载这个类时它只会保持为空。</p>
 */
public final class GravityPaintCache {
    private static ResourceLocation dimension;
    private static final Map<Long, Map<Long, Integer>> chunks = new HashMap<>();
    private static final Map<Long, Long> revisions = new HashMap<>();
    private static long revision;
    public static long revision(long chunk) { return revisions.getOrDefault(chunk, -1L); }
    public static void invalidate(BlockPos pos) {
        long chunk = net.minecraft.world.level.ChunkPos.asLong(pos);
        if (chunks.containsKey(chunk)) revisions.put(chunk, ++revision);
    }

    /** 客户端每次 tick 校验一次维度，切维度时整体丢弃旧数据。 */
    public static void setDimension(ResourceLocation key) {
        if (dimension != null && dimension.equals(key)) return;
        dimension = key;
        chunks.clear();
        revisions.clear();
    }

    public static boolean matches(ResourceLocation key) { return key.equals(dimension); }

    public static boolean hasPaintInChunk(ResourceLocation key, long chunkKey) {
        return matches(key) && chunks.containsKey(chunkKey);
    }

    private static boolean accepts(ResourceLocation key) {
        if (dimension == null) dimension = key;
        return dimension.equals(key);
    }

    /** 用一个区块的完整内容替换本地副本；空数组表示这个区块没有任何油漆。 */
    public static void putChunk(ResourceLocation key, long chunkKey, long[] entries) {
        if (!accepts(key)) return;
        revisions.put(chunkKey, ++revision);
        if (entries.length == 0) {
            chunks.remove(chunkKey);
            return;
        }
        Map<Long, Integer> chunk = new HashMap<>();
        for (int i = 0; i + 1 < entries.length; i += 2) {
            int mask = (int) entries[i + 1] & GravityPaintData.ALL_FACES;
            if (mask != 0) chunk.put(entries[i], mask);
        }
        if (chunk.isEmpty()) chunks.remove(chunkKey); else chunks.put(chunkKey, chunk);
    }

    public static void dropChunk(long chunkKey) { chunks.remove(chunkKey); revisions.remove(chunkKey); }

    public static void setMask(ResourceLocation key, BlockPos pos, int mask) {
        if (!accepts(key)) return;
        long chunkKey = net.minecraft.world.level.ChunkPos.asLong(pos);
        revisions.put(chunkKey, ++revision);
        Map<Long, Integer> chunk = chunks.get(chunkKey);
        if (mask == 0) {
            if (chunk == null) return;
            chunk.remove(pos.asLong());
            if (chunk.isEmpty()) chunks.remove(chunkKey);
            return;
        }
        if (chunk == null) {
            chunk = new HashMap<>();
            chunks.put(chunkKey, chunk);
        }
        chunk.put(pos.asLong(), mask & GravityPaintData.ALL_FACES);
    }

    public static int mask(ResourceLocation key, BlockPos pos) {
        if (!matches(key)) return 0;
        Map<Long, Integer> chunk = chunks.get(net.minecraft.world.level.ChunkPos.asLong(pos));
        return chunk == null ? 0 : chunk.getOrDefault(pos.asLong(), 0);
    }

    public static boolean isPainted(ResourceLocation key, BlockPos pos, Direction face) {
        return (mask(key, pos) & GravityPaintData.bit(face)) != 0;
    }

    /** 渲染用只读视图：区块 → (方块 → 掩码)。 */
    public static Map<Long, Map<Long, Integer>> chunks() { return Collections.unmodifiableMap(chunks); }

    public static void clear() {
        chunks.clear();
        revisions.clear();
        dimension = null;
    }

    private GravityPaintCache() {}
}
