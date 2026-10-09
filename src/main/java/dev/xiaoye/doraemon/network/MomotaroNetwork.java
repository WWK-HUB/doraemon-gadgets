package dev.xiaoye.doraemon.network;

import dev.xiaoye.doraemon.client.momotaro.ClientMomotaroState;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;
import java.util.UUID;
import java.util.function.Supplier;

/** 桃太郎驯服状态同步：客户端只需要「哪个实体被驯服」，控制权永远由服务端裁决。 */
public final class MomotaroNetwork {
    private static SimpleChannel channel;

    public static void register(SimpleChannel shared) {
        channel = shared;
        shared.messageBuilder(TamedMessage.class, 18, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(TamedMessage::encode).decoder(TamedMessage::decode).consumerMainThread(TamedMessage::handle).add();
    }

    /** 驯服发生时广播给所有看得见该实体的玩家。 */
    public static void tamed(Entity subject, boolean tamed, UUID owner) {
        channel.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> subject),
                new TamedMessage(subject.getId(), tamed, owner));
    }

    /** 新观察者开始追踪时单独补发。 */
    public static void tamedTo(ServerPlayer viewer, Entity subject, boolean tamed, UUID owner) {
        channel.send(PacketDistributor.PLAYER.with(() -> viewer), new TamedMessage(subject.getId(), tamed, owner));
    }

    public record TamedMessage(int entityId, boolean tamed, UUID owner) {
        static void encode(TamedMessage p, FriendlyByteBuf b) {
            b.writeVarInt(p.entityId); b.writeBoolean(p.tamed); b.writeUUID(p.owner);
        }

        static TamedMessage decode(FriendlyByteBuf b) {
            return new TamedMessage(b.readVarInt(), b.readBoolean(), b.readUUID());
        }

        static void handle(TamedMessage p, Supplier<NetworkEvent.Context> c) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientMomotaroState.receive(p));
        }
    }

    private MomotaroNetwork() {}
}
