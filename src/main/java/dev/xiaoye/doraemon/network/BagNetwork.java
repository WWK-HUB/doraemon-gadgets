package dev.xiaoye.doraemon.network;

import dev.xiaoye.doraemon.bag.BagService;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.simple.SimpleChannel;
import java.util.function.Supplier;

/**
 * Two client requests, no answers: a quick-slot number and "open the bag I wear".
 * Neither carries items, ids or destinations — the server resolves all of that.
 */
public final class BagNetwork {
    private static SimpleChannel channel;

    public static void register(SimpleChannel shared) {
        channel = shared;
        shared.messageBuilder(QuickSlot.class, 7, NetworkDirection.PLAY_TO_SERVER)
                .encoder(QuickSlot::encode).decoder(QuickSlot::decode).consumerMainThread(QuickSlot::handle).add();
        shared.messageBuilder(OpenWornBag.class, 8, NetworkDirection.PLAY_TO_SERVER)
                .encoder(OpenWornBag::encode).decoder(OpenWornBag::decode).consumerMainThread(OpenWornBag::handle).add();
        shared.messageBuilder(OpenCarriedBag.class, 24, NetworkDirection.PLAY_TO_SERVER)
                .encoder(OpenCarriedBag::encode).decoder(OpenCarriedBag::decode).consumerMainThread(OpenCarriedBag::handle).add();
    }

    public static void quickSlot(int slot) {
        channel.sendToServer(new QuickSlot(slot));
    }

    public static void openWornBag() {
        channel.sendToServer(new OpenWornBag());
    }

    public static void openCarriedBag() { channel.sendToServer(new OpenCarriedBag()); }

    public record OpenCarriedBag() {
        static void encode(OpenCarriedBag packet, FriendlyByteBuf buffer) {}
        static OpenCarriedBag decode(FriendlyByteBuf buffer) { return new OpenCarriedBag(); }
        static void handle(OpenCarriedBag packet, Supplier<NetworkEvent.Context> context) {
            ServerPlayer player = context.get().getSender();
            if (player != null) BagService.openCarried(player);
        }
    }

    public record QuickSlot(int slot) {
        static void encode(QuickSlot packet, FriendlyByteBuf buffer) { buffer.writeVarInt(packet.slot); }
        static QuickSlot decode(FriendlyByteBuf buffer) { return new QuickSlot(buffer.readVarInt()); }
        static void handle(QuickSlot packet, Supplier<NetworkEvent.Context> context) {
            ServerPlayer player = context.get().getSender();
            if (player != null) BagService.quickSlot(player, packet.slot);
        }
    }

    public record OpenWornBag() {
        static void encode(OpenWornBag packet, FriendlyByteBuf buffer) {}
        static OpenWornBag decode(FriendlyByteBuf buffer) { return new OpenWornBag(); }
        static void handle(OpenWornBag packet, Supplier<NetworkEvent.Context> context) {
            ServerPlayer player = context.get().getSender();
            if (player != null) BagService.openWorn(player);
        }
    }

    private BagNetwork() {}
}
