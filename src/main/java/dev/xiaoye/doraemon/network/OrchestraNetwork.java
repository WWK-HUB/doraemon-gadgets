package dev.xiaoye.doraemon.network;

import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.client.orchestra.OrchestraClient;
import dev.xiaoye.doraemon.orchestra.OrchestraEntity;
import dev.xiaoye.doraemon.orchestra.TrackMetadata;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

@Mod.EventBusSubscriber(modid = DoraemonGadgets.MOD_ID)
public final class OrchestraNetwork {
    public enum Action { CLOSE, ADD, DELETE, SELECT, MODE, BUFF, START, STOP, NEXT, PREVIOUS, RECALL }
    private record Session(UUID token, UUID entity, long lastRequest) {
        Session(UUID token, UUID entity) { this(token, entity, 0); }
    }
    private static final Map<UUID, Session> SESSIONS = new HashMap<>();
    private static SimpleChannel channel;
    public static void register(SimpleChannel value) {
        channel = value;
        value.messageBuilder(Request.class, 10, NetworkDirection.PLAY_TO_SERVER)
                .encoder(Request::encode).decoder(Request::decode).consumerMainThread(Request::handle).add();
        value.messageBuilder(Config.class, 11, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Config::encode).decoder(Config::decode).consumerMainThread(Config::handle).add();
        value.messageBuilder(Ready.class, 12, NetworkDirection.PLAY_TO_SERVER)
                .encoder(Ready::encode).decoder(Ready::decode).consumerMainThread(Ready::handle).add();
        value.messageBuilder(Prepare.class, 13, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Prepare::encode).decoder(Prepare::decode).consumerMainThread(Prepare::handle).add();
        value.messageBuilder(State.class, 14, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(State::encode).decoder(State::decode).consumerMainThread(State::handle).add();
    }
    public record Request(UUID token, UUID entity, Action action, int number, CompoundTag track, long requestId) {
        public Request(UUID token, UUID entity, Action action, int number, CompoundTag track) { this(token, entity, action, number, track, 0); }
        static void encode(Request p, FriendlyByteBuf b) {
            b.writeUUID(p.token); b.writeUUID(p.entity); b.writeEnum(p.action); b.writeVarInt(p.number); b.writeNbt(p.track); b.writeLong(p.requestId);
        }
        static Request decode(FriendlyByteBuf b) {
            return new Request(b.readUUID(), b.readUUID(), b.readEnum(Action.class), b.readVarInt(), b.readNbt(), b.readLong());
        }
        static void handle(Request p, Supplier<NetworkEvent.Context> context) {
            ServerPlayer player = context.get().getSender(); if (player == null) return;
            Session session = SESSIONS.get(player.getUUID());
            if (session == null || !session.token().equals(p.token) || !session.entity().equals(p.entity)) { reject(player, p); return; }
            if (p.action == Action.CLOSE) { SESSIONS.remove(player.getUUID()); return; }
            if (!(player.serverLevel().getEntity(p.entity) instanceof OrchestraEntity entity) || !authorized(player, entity, true)) {
                SESSIONS.remove(player.getUUID()); reject(player, p); return;
            }
            if (p.requestId <= 0 || p.requestId <= session.lastRequest) { reject(player, p); return; }
            if (p.requestId > 0) SESSIONS.put(player.getUUID(), new Session(session.token, session.entity, p.requestId));
            switch (p.action) {
                case ADD -> { TrackMetadata track = p.track == null ? null : TrackMetadata.load(p.track); if (track != null) entity.addTrack(track); }
                case DELETE -> entity.deleteTrack(p.number);
                case SELECT -> entity.select(p.number);
                case MODE -> entity.setMode(p.number);
                case BUFF -> entity.setBuff(p.number);
                case START -> entity.prepare();
                case STOP -> entity.stop();
                case NEXT -> entity.next();
                case PREVIOUS -> entity.previous();
                case RECALL -> {
                    ItemStack stack = entity.recall();
                    if (!player.getInventory().add(stack)) player.drop(stack, false);
                    SESSIONS.remove(player.getUUID()); channel.send(PacketDistributor.PLAYER.with(() -> player), new Config(closeTag(p.token)));
                    return;
                }
                default -> {}
            }
            publish(player, entity, false);
        }
    }
    public record Config(CompoundTag data) {
        static void encode(Config p, FriendlyByteBuf b) { b.writeNbt(p.data); }
        static Config decode(FriendlyByteBuf b) { return new Config(b.readNbt()); }
        static void handle(Config p, Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> OrchestraClient.config(p.data));
        }
    }
    public record Ready(UUID entity, int sequence, boolean success, boolean ended) {
        static void encode(Ready p, FriendlyByteBuf b) {
            b.writeUUID(p.entity); b.writeVarInt(p.sequence); b.writeBoolean(p.success); b.writeBoolean(p.ended);
        }
        static Ready decode(FriendlyByteBuf b) { return new Ready(b.readUUID(), b.readVarInt(), b.readBoolean(), b.readBoolean()); }
        static void handle(Ready p, Supplier<NetworkEvent.Context> context) {
            ServerPlayer player = context.get().getSender(); if (player == null) return;
            if (!(player.serverLevel().getEntity(p.entity) instanceof OrchestraEntity entity) || !authorized(player, entity, false)) return;
            if (p.ended) { if (entity.isPerforming() && entity.generation() == p.sequence) entity.finished(); }
            else if (!p.success && entity.isPerforming() && entity.generation() == p.sequence) entity.stop();
            else entity.prepared(player, p.sequence, p.success);
        }
    }
    public record Prepare(UUID entity, int entityId, int sequence, long songId) {
        static void encode(Prepare p, FriendlyByteBuf b) {
            b.writeUUID(p.entity); b.writeVarInt(p.entityId); b.writeVarInt(p.sequence); b.writeVarLong(p.songId);
        }
        static Prepare decode(FriendlyByteBuf b) { return new Prepare(b.readUUID(), b.readVarInt(), b.readVarInt(), b.readVarLong()); }
        static void handle(Prepare p, Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> OrchestraClient.prepare(p));
        }
    }
    public record State(UUID entity, int entityId, ResourceLocation dimension, int sequence, long songId,
                        long startTick, boolean playing, boolean following) {
        static void encode(State p, FriendlyByteBuf b) {
            b.writeUUID(p.entity); b.writeVarInt(p.entityId); b.writeResourceLocation(p.dimension);
            b.writeVarInt(p.sequence); b.writeVarLong(p.songId); b.writeLong(p.startTick);
            b.writeBoolean(p.playing); b.writeBoolean(p.following);
        }
        static State decode(FriendlyByteBuf b) {
            return new State(b.readUUID(), b.readVarInt(), b.readResourceLocation(), b.readVarInt(), b.readVarLong(),
                    b.readLong(), b.readBoolean(), b.readBoolean());
        }
        static void handle(State p, Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> OrchestraClient.state(p));
        }
    }
    private static boolean authorized(ServerPlayer player, OrchestraEntity entity, boolean near) {
        return player.getUUID().equals(entity.owner()) && entity.level() == player.level()
                && !entity.isRemoved() && player.isAlive() && !player.isSpectator()
                && (!near || player.distanceToSqr(entity) <= 64);
    }
    public static void open(ServerPlayer player, OrchestraEntity entity) {
        if (!authorized(player, entity, true)) return;
        SESSIONS.put(player.getUUID(), new Session(UUID.randomUUID(), entity.getUUID())); publish(player, entity, true);
    }
    public static void login(ServerPlayer player) {
        CompoundTag tag = new CompoundTag(); tag.putBoolean("LoginOnly", true);
        channel.send(PacketDistributor.PLAYER.with(() -> player), new Config(tag));
    }
    private static void publish(ServerPlayer player, OrchestraEntity entity, boolean open) {
        Session session = SESSIONS.get(player.getUUID()); if (session == null) return;
        CompoundTag data = entity.saveConfiguration();
        net.minecraft.nbt.ListTag choices=new net.minecraft.nbt.ListTag();
        OrchestraEntity.effectChoices().forEach(effect -> choices.add(net.minecraft.nbt.StringTag.valueOf(
                net.minecraftforge.registries.ForgeRegistries.MOB_EFFECTS.getKey(effect).toString())));
        data.put("EffectChoices",choices); data.putInt("EffectIndex",entity.effectIndex());
        data.putUUID("Session", session.token()); data.putUUID("Entity", entity.getUUID());
        data.putLong("RequestId", session.lastRequest);
        data.putBoolean("Open", open); data.putBoolean("Playing", entity.isPerforming());
        data.putBoolean("Following", entity.isFollowing());
        channel.send(PacketDistributor.PLAYER.with(() -> player), new Config(data));
    }
    private static CompoundTag closeTag(UUID token) { CompoundTag tag = new CompoundTag(); tag.putUUID("Session", token); tag.putBoolean("Close", true); return tag; }
    private static void reject(ServerPlayer player, Request request) {
        CompoundTag tag = closeTag(request.token); tag.putBoolean("Rejected", true); tag.putLong("RequestId", request.requestId);
        channel.send(PacketDistributor.PLAYER.with(() -> player), new Config(tag));
    }
    public static void request(UUID token, UUID entity, Action action, int number, TrackMetadata track) {
        channel.sendToServer(new Request(token, entity, action, number, track == null ? null : track.save()));
    }
    public static void request(UUID token, UUID entity, Action action, int number, TrackMetadata track, long requestId) {
        channel.sendToServer(new Request(token, entity, action, number, track == null ? null : track.save(), requestId));
    }
    public static void ready(UUID entity, int sequence, boolean success, boolean ended) {
        channel.sendToServer(new Ready(entity, sequence, success, ended));
    }
    public static void prepare(ServerPlayer owner, OrchestraEntity entity, TrackMetadata track) {
        channel.send(PacketDistributor.PLAYER.with(() -> owner),
                new Prepare(entity.getUUID(), entity.getId(), entity.generation(), track.id()));
    }
    public static void broadcast(OrchestraEntity entity) {
        if (!(entity.level() instanceof ServerLevel level)) return;
        long song = entity.tracks().isEmpty() ? 0 : entity.tracks().get(entity.selected()).id();
        State state = new State(entity.getUUID(), entity.getId(), level.dimension().location(), entity.generation(), song,
                entity.startTick(), entity.isPerforming(), entity.isFollowing());
        channel.send(PacketDistributor.TRACKING_ENTITY.with(() -> entity), state);
        ServerPlayer owner = level.getServer().getPlayerList().getPlayer(entity.owner());
        if (owner != null && owner.level() == level) channel.send(PacketDistributor.PLAYER.with(() -> owner), state);
    }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        SESSIONS.remove(event.getEntity().getUUID());
    }
    @SubscribeEvent public static void stopped(ServerStoppedEvent event) { SESSIONS.clear(); }
    private OrchestraNetwork() {}
}
