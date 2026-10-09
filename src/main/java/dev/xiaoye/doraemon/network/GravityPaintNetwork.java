package dev.xiaoye.doraemon.network;

import dev.xiaoye.doraemon.client.gravitypaint.GravityPaintClient;
import dev.xiaoye.doraemon.gravitypaint.GravityManager;
import dev.xiaoye.doraemon.gravitypaint.GravityPaintData;
import dev.xiaoye.doraemon.gravitypaint.PaintSurface;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.world.phys.Vec3;
import java.util.function.Supplier;

/**
 * 重力油漆的网络：服务端把油漆数据与实体的主观重力状态推给客户端，客户端只负责渲染与本地预测。
 *
 * <ul>
 *   <li>{@link PaintChunk}：玩家开始监听一个区块时，把这个区块已有的油漆整块发过去
 *       （登录、切换维度、重新进入都走这条路，所以新玩家一定能看到已有油漆）；</li>
 *   <li>{@link PaintUpdate}：新增 / 清除 / 方块被破坏时更新单个方块；</li>
 *   <li>{@link GravityState}：实体的主观重力方向与当前支撑面，供客户端摄像机和其他玩家的姿态使用。</li>
 * </ul>
 */
public final class GravityPaintNetwork {
    private static SimpleChannel channel;
    private static final AtomicLong STATE_SEQUENCE = new AtomicLong();

    public static void register(SimpleChannel shared) {
        channel = shared;
        shared.messageBuilder(PaintChunk.class, 21, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(PaintChunk::encode).decoder(PaintChunk::decode).consumerMainThread(PaintChunk::handle).add();
        shared.messageBuilder(PaintUpdate.class, 22, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(PaintUpdate::encode).decoder(PaintUpdate::decode).consumerMainThread(PaintUpdate::handle).add();
        shared.messageBuilder(GravityState.class, 23, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(GravityState::encode).decoder(GravityState::decode).consumerMainThread(GravityState::handle).add();
    }

    /** 把一个区块的油漆内容发给指定玩家。 */
    public static void chunkTo(ServerPlayer player, ServerLevel level, long chunkKey) {
        Map<Long, Integer> faces = GravityPaintData.get(level).inChunk(chunkKey);
        long[] entries = new long[faces.size() * 2];
        int index = 0;
        for (Map.Entry<Long, Integer> entry : faces.entrySet()) {
            entries[index++] = entry.getKey();
            entries[index++] = entry.getValue();
        }
        channel.send(PacketDistributor.PLAYER.with(() -> player),
                new PaintChunk(level.dimension().location(), chunkKey, entries));
    }

    /** 通知所有正在监看该区块的玩家：这个方块的油漆变了。 */
    public static void paintUpdate(ServerLevel level, BlockPos pos, int mask) {
        channel.send(PacketDistributor.TRACKING_CHUNK.with(() -> level.getChunkAt(pos)),
                new PaintUpdate(level.dimension().location(), pos.asLong(), mask));
    }

    /** 玩家不再监听区块：让客户端丢掉这份副本。 */
    public static void clearChunk(ServerPlayer player, ServerLevel level, long chunkKey) {
        channel.send(PacketDistributor.PLAYER.with(() -> player),
                new PaintChunk(level.dimension().location(), chunkKey, new long[0]));
    }

    /** 把某个实体的主观重力状态广播给追踪它的玩家，以及它自己。 */
    public static void gravityState(net.minecraft.world.entity.Entity subject) {
        channel.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> subject), gravityStatePacket(subject));
    }

    /** 把某个实体的状态只发给一个玩家（用于玩家刚进入服务器时的补发）。 */
    public static void gravityStateTo(ServerPlayer viewer, net.minecraft.world.entity.Entity subject) {
        channel.send(PacketDistributor.PLAYER.with(() -> viewer), gravityStatePacket(subject));
    }

    private static GravityState gravityStatePacket(net.minecraft.world.entity.Entity subject) {
        dev.xiaoye.doraemon.gravitypaint.GravityState state = GravityManager.peek(subject);
        Direction gravity = state == null ? Direction.DOWN : state.gravity();
        PaintSurface surface = state == null ? null : state.surface();
        return new GravityState(subject.level().dimension().location(), subject.getId(), subject.getUUID(),
                STATE_SEQUENCE.incrementAndGet(), gravity.ordinal(), surface == null,
                surface == null ? BlockPos.ZERO : surface.pos(),
                surface == null ? 0 : surface.face().ordinal(), subject.position(), subject.getDeltaMovement());
    }

    /** 单个区块的油漆内容（空数组 = 该区块没有油漆）。 */
    public record PaintChunk(ResourceLocation dimension, long chunkKey, long[] entries) {
        static void encode(PaintChunk packet, FriendlyByteBuf buf) {
            buf.writeResourceLocation(packet.dimension);
            buf.writeLong(packet.chunkKey);
            buf.writeVarInt(packet.entries.length);
            for (long entry : packet.entries) buf.writeLong(entry);
        }
        static PaintChunk decode(FriendlyByteBuf buf) {
            ResourceLocation dimension = buf.readResourceLocation();
            long chunkKey = buf.readLong();
            long[] entries = new long[buf.readVarInt()];
            for (int i = 0; i < entries.length; i++) entries[i] = buf.readLong();
            return new PaintChunk(dimension, chunkKey, entries);
        }
        static void handle(PaintChunk packet, Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> GravityPaintClient.receiveChunk(packet));
        }
    }

    /** 单个方块的油漆掩码。 */
    public record PaintUpdate(ResourceLocation dimension, long pos, int mask) {
        static void encode(PaintUpdate packet, FriendlyByteBuf buf) {
            buf.writeResourceLocation(packet.dimension);
            buf.writeLong(packet.pos);
            buf.writeByte(packet.mask);
        }
        static PaintUpdate decode(FriendlyByteBuf buf) {
            return new PaintUpdate(buf.readResourceLocation(), buf.readLong(), buf.readByte());
        }
        static void handle(PaintUpdate packet, Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> GravityPaintClient.receivePaint(packet));
        }
    }

    /** 实体的主观重力状态。 */
    public record GravityState(ResourceLocation dimension, int entityId, UUID entityUuid, long sequence,
                               int gravity, boolean unlocked, BlockPos surfacePos, int surfaceFace, Vec3 feet, Vec3 velocity) {
        static void encode(GravityState packet, FriendlyByteBuf buf) {
            buf.writeResourceLocation(packet.dimension);
            buf.writeVarInt(packet.entityId);
            buf.writeUUID(packet.entityUuid);
            buf.writeLong(packet.sequence);
            buf.writeByte(packet.gravity);
            buf.writeBoolean(packet.unlocked);
            buf.writeBlockPos(packet.surfacePos);
            buf.writeByte(packet.surfaceFace);
            buf.writeDouble(packet.feet.x); buf.writeDouble(packet.feet.y); buf.writeDouble(packet.feet.z);
            buf.writeDouble(packet.velocity.x); buf.writeDouble(packet.velocity.y); buf.writeDouble(packet.velocity.z);
        }
        static GravityState decode(FriendlyByteBuf buf) {
            return new GravityState(buf.readResourceLocation(), buf.readVarInt(), buf.readUUID(), buf.readLong(),
                    buf.readByte(), buf.readBoolean(), buf.readBlockPos(), buf.readByte(),
                    new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()),
                    new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()));
        }
        static void handle(GravityState packet, Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> GravityPaintClient.receiveState(packet));
        }
    }

    private GravityPaintNetwork() {}
}
