package dev.xiaoye.doraemon.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;
import java.util.function.Supplier;

/** The held item is validated by vanilla use; only its reader receives the open-screen packet. */
public final class EncyclopediaNetwork {
    private static SimpleChannel channel;
    public static void register(SimpleChannel shared) {
        channel = shared;
        shared.messageBuilder(Open.class, 25, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Open::encode).decoder(Open::decode).consumerMainThread(Open::handle).add();
    }
    public static void open(ServerPlayer player) {
        if (player.isAlive() && !player.isSpectator())
            channel.send(PacketDistributor.PLAYER.with(() -> player), new Open());
    }
    public record Open() {
        static void encode(Open message, FriendlyByteBuf buffer) {}
        static Open decode(FriendlyByteBuf buffer) { return new Open(); }
        static void handle(Open message, Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> dev.xiaoye.doraemon.client.encyclopedia.EncyclopediaScreen.open());
        }
    }
    private EncyclopediaNetwork() {}
}
