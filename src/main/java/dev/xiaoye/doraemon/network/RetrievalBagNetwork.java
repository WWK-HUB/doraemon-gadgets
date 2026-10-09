package dev.xiaoye.doraemon.network;

import dev.xiaoye.doraemon.client.retrieval.RetrievalBagScreen;
import dev.xiaoye.doraemon.retrieval.RetrievalBagService;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.function.Supplier;

public final class RetrievalBagNetwork {
    private static SimpleChannel channel;
    public static void register(SimpleChannel shared) {
        channel = shared;
        shared.messageBuilder(Request.class, 19, NetworkDirection.PLAY_TO_SERVER)
                .encoder(Request::encode).decoder(Request::decode).consumerMainThread(Request::handle).add();
        shared.messageBuilder(Snapshot.class, 20, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Snapshot::encode).decoder(Snapshot::decode).consumerMainThread(Snapshot::handle).add();
    }
    public static void request(CompoundTag tag) { channel.sendToServer(new Request(tag)); }
    public static void snapshot(ServerPlayer player, CompoundTag tag) {
        channel.send(PacketDistributor.PLAYER.with(() -> player), new Snapshot(tag));
    }
    public record Request(CompoundTag tag) {
        static void encode(Request packet, FriendlyByteBuf buf) { buf.writeNbt(packet.tag); }
        static Request decode(FriendlyByteBuf buf) { return new Request(buf.readNbt()); }
        static void handle(Request packet, Supplier<NetworkEvent.Context> context) {
            ServerPlayer player = context.get().getSender();
            if (player != null && packet.tag != null) RetrievalBagService.request(player, packet.tag);
        }
    }
    public record Snapshot(CompoundTag tag) {
        static void encode(Snapshot packet, FriendlyByteBuf buf) { buf.writeNbt(packet.tag); }
        static Snapshot decode(FriendlyByteBuf buf) { return new Snapshot(buf.readNbt()); }
        static void handle(Snapshot packet, Supplier<NetworkEvent.Context> context) {
            if (packet.tag != null) DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> RetrievalBagScreen.receive(packet.tag));
        }
    }
    private RetrievalBagNetwork() {}
}
