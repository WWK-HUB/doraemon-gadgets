package dev.xiaoye.doraemon.gravitypaint;

import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.network.GravityPaintNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.item.ItemTossEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.ChunkWatchEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 服务端侧的油漆维护：方块破坏同步、按区块下发油漆、实体重力状态广播、以及周期性的失效清理。
 *
 * <p>油漆数据本身永远以服务端为准；客户端只接收结果。</p>
 */
@Mod.EventBusSubscriber(modid = DoraemonGadgets.MOD_ID)
public final class GravityPaintEvents {
    private static final int INSPECTION_BUDGET = 64;
    /** 上一次广播给客户端的实体状态，只在变化时同步。 */
    private static final Map<UUID, SentState> LAST_SENT = new HashMap<>();

    private record SentState(Direction gravity, BlockPos pos, Direction face) {}

    /** Runs only after an actual chunk block replacement, including pistons and commands. */
    public static void blockReplaced(ServerLevel level, BlockPos pos,
                                     net.minecraft.world.level.block.state.BlockState before,
                                     net.minecraft.world.level.block.state.BlockState after) {
        if (before == null || (before.is(after.getBlock()) && after.isCollisionShapeFullBlock(level, pos))) return;
        GravityPaintData data = GravityPaintData.get(level);
        if (data.clearBlock(pos) != 0) GravityPaintNetwork.paintUpdate(level, pos, 0);
    }

    /** 玩家开始监听一个区块：把这个区块已有的油漆整块发过去（登录、切维度、重新进入都走这里）。 */
    @SubscribeEvent public static void watchChunk(ChunkWatchEvent.Watch event) {
        GravityPaintNetwork.chunkTo(event.getPlayer(), event.getLevel(), event.getPos().toLong());
    }

    /** 玩家不再监听该区块：让客户端丢掉这份副本。 */
    @SubscribeEvent public static void unwatchChunk(ChunkWatchEvent.UnWatch event) {
        GravityPaintNetwork.clearChunk(event.getPlayer(), event.getLevel(), event.getPos().toLong());
    }

    /** 玩家加入：把已经在墙上/天花板上的其他玩家状态补发给新玩家。 */
    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        GravityManager.state(player); // 从玩家自身 ForgeData 恢复依附面。
        player.setPos(player.getX(), player.getY(), player.getZ()); // 用恢复后的方向重建碰撞箱。
        GravityManager.serverPlayerTick(player);
        ServerLevel level = player.serverLevel();
        for (ServerPlayer other : level.getServer().getPlayerList().getPlayers()) {
            if (other.level() != level) continue;
            GravityPaintNetwork.gravityStateTo(player, other);
        }
    }

    /** 实体主观重力状态：变化时按实体追踪范围广播。 */
    @SubscribeEvent public static void playerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        GravityManager.serverPlayerTick(player);
        GravityState state = GravityManager.peek(player);
        SentState current = state == null || !state.locked()
                ? new SentState(state == null ? Direction.DOWN : state.gravity(), BlockPos.ZERO, null)
                : new SentState(state.gravity(), state.surface().pos(), state.surface().face());
        SentState previous = LAST_SENT.get(player.getUUID());
        if (current.equals(previous)) return;
        LAST_SENT.put(player.getUUID(), current);
        GravityPaintNetwork.gravityState(player);
    }

    @SubscribeEvent public static void itemToss(ItemTossEvent event) {
        if (!event.getEntity().level().isClientSide())
            GravityManager.inheritToss(event.getPlayer(), event.getEntity());
    }

    @SubscribeEvent public static void startTracking(PlayerEvent.StartTracking event) {
        if (!(event.getEntity() instanceof ServerPlayer viewer)) return;
        if (event.getTarget() instanceof ServerPlayer || event.getTarget() instanceof net.minecraft.world.entity.item.ItemEntity)
            GravityPaintNetwork.gravityStateTo(viewer, event.getTarget());
    }

    /** 周期性清理：方块换成非完整形状（爆炸、活塞、指令）后，油漆记录自动作废并同步。 */
    @SubscribeEvent public static void serverTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)) return;
        GravityPaintData data = GravityPaintData.get(level);
        if (data.isEmpty()) return;
        int budget = Math.min(INSPECTION_BUDGET, data.paintedBlocks());
        for (int i = 0; i < budget; i++) {
            BlockPos pos = data.nextInspection();
            if (pos == null || !level.hasChunkAt(pos)) continue;
            var block = level.getBlockState(pos);
            if (!block.isCollisionShapeFullBlock(level, pos) || !data.matchesBlock(pos, block)) {
                data.clearBlock(pos);
                GravityPaintNetwork.paintUpdate(level, pos, 0);
            }
        }
    }

    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        GravityManager.forget(event.getEntity());
        LAST_SENT.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent public static void changeDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        GravityManager.clearForTransfer(event.getEntity());
        LAST_SENT.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent public static void respawn(PlayerEvent.PlayerRespawnEvent event) {
        GravityManager.clearForTransfer(event.getEntity());
        LAST_SENT.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent public static void leaveLevel(net.minecraftforge.event.entity.EntityLeaveLevelEvent event) {
        if (!event.getLevel().isClientSide()) GravityManager.forget(event.getEntity());
    }

    @SubscribeEvent public static void stopped(ServerStoppedEvent event) {
        GravityManager.forgetAll(false);
        LAST_SENT.clear();
    }

    private GravityPaintEvents() {}
}
