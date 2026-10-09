package dev.xiaoye.doraemon.network;

import dev.xiaoye.doraemon.client.adaptation.AdaptationClient;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;
import java.util.function.Supplier;

/**
 * 适应灯只有一个客户端消息：谁照了谁。
 * 光束、扫描环和粒子全部由客户端按这条消息画出来，服务端不保存视觉状态。
 */
public final class AdaptationNetwork {
    private static SimpleChannel channel;

    public static void register(SimpleChannel shared) {
        channel = shared;
        shared.messageBuilder(ScanMessage.class, 17, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(ScanMessage::encode).decoder(ScanMessage::decode).consumerMainThread(ScanMessage::handle).add();
    }

    public static void scan(Entity user, Entity target) {
        channel.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> user),
                new ScanMessage(user.getId(), target.getId(), user.level().dimension().location()));
    }

    public record ScanMessage(int userId, int targetId, ResourceLocation dimension) {
        static void encode(ScanMessage packet, FriendlyByteBuf buf) {
            buf.writeVarInt(packet.userId); buf.writeVarInt(packet.targetId); buf.writeResourceLocation(packet.dimension);
        }
        static ScanMessage decode(FriendlyByteBuf buf) {
            return new ScanMessage(buf.readVarInt(), buf.readVarInt(), buf.readResourceLocation());
        }
        static void handle(ScanMessage packet, Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> AdaptationClient.receive(packet));
        }
    }

    private AdaptationNetwork() {}
}
