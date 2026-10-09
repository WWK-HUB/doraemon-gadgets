package dev.xiaoye.doraemon.network;

import dev.xiaoye.doraemon.anywheredoor.DoorConfigService;
import dev.xiaoye.doraemon.client.door.DoorScreen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.*;
import net.minecraftforge.network.simple.SimpleChannel;
import java.util.UUID;
import java.util.function.Supplier;

public final class DoorNetwork {
    private static SimpleChannel channel;
    public enum Action { CREATE, EDIT, DELETE, BIND, CLOSE }
    public static void register(SimpleChannel shared) {
        channel = shared;
        shared.messageBuilder(Request.class, 2, NetworkDirection.PLAY_TO_SERVER)
                .encoder(Request::encode).decoder(Request::decode).consumerMainThread(Request::handle).add();
        shared.messageBuilder(Snapshot.class, 3, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((p, b) -> b.writeNbt(p.data)).decoder(b -> new Snapshot(b.readNbt()))
                .consumerMainThread(Snapshot::handle).add();
    }
    public static void request(UUID session, Action action, UUID waypoint, String name, String note) {
        channel.sendToServer(new Request(session, action, waypoint, name, note));
    }
    public static void request(UUID session, Action action, UUID waypoint, String name, String note, long requestId) {
        channel.sendToServer(new Request(session, action, waypoint, name, note, requestId));
    }
    public static void send(ServerPlayer player, CompoundTag snapshot) {
        channel.send(PacketDistributor.PLAYER.with(() -> player), new Snapshot(snapshot));
    }
    // No client-provided coordinates, dimensions, door identities or Pair IDs.
    public record Request(UUID session, Action action, UUID waypoint, String name, String note, long requestId) {
        public Request(UUID session, Action action, UUID waypoint, String name, String note) {
            this(session, action, waypoint, name, note, 0);
        }
        static void encode(Request p, FriendlyByteBuf b) {
            b.writeUUID(p.session); b.writeEnum(p.action); b.writeBoolean(p.waypoint != null);
            if (p.waypoint != null) b.writeUUID(p.waypoint);
            b.writeUtf(p.name, 64); b.writeUtf(p.note, 256); b.writeLong(p.requestId);
        }
        static Request decode(FriendlyByteBuf b) {
            return new Request(b.readUUID(), b.readEnum(Action.class), b.readBoolean() ? b.readUUID() : null, b.readUtf(64), b.readUtf(256), b.readLong());
        }
        static void handle(Request p, Supplier<NetworkEvent.Context> ctx) {
            ServerPlayer player = ctx.get().getSender(); if (player != null) DoorConfigService.handle(player, p);
        }
    }
    public record Snapshot(CompoundTag data) {
        static void handle(Snapshot p, Supplier<NetworkEvent.Context> ctx) {
            if (p.data != null) DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> DoorScreen.receive(p.data));
        }
    }
    private DoorNetwork() {}
}
