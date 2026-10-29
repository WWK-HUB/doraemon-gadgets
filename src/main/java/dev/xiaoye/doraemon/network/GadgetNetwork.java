package dev.xiaoye.doraemon.network;

import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.client.TakeCopterClient;
import dev.xiaoye.doraemon.takecopter.FlightController;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;
import java.util.function.Supplier;

public final class GadgetNetwork {
    private static final String VERSION = "30";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            ResourceLocation.fromNamespaceAndPath(DoraemonGadgets.MOD_ID, "main"), () -> VERSION, VERSION::equals, VERSION::equals);
    public static void register() {
        CHANNEL.messageBuilder(AirCannonShot.class, 9, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(AirCannonShot::encode).decoder(AirCannonShot::decode).consumerMainThread(AirCannonShot::handle).add();
        CHANNEL.messageBuilder(ShockGunShot.class, 26, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(ShockGunShot::encode).decoder(ShockGunShot::decode).consumerMainThread(ShockGunShot::handle).add();
        RingNetwork.register(CHANNEL);
        PortalNetwork.register(CHANNEL);
        TimeClothNetwork.register(CHANNEL);
        MantleNetwork.register(CHANNEL);
        GourmetNetwork.register(CHANNEL);
        MiniDoraNetwork.register(CHANNEL);
        CHANNEL.messageBuilder(TunnelTravel.class, 4, NetworkDirection.PLAY_TO_SERVER)
                .encoder(TunnelTravel::encode).decoder(TunnelTravel::decode).consumerMainThread(TunnelTravel::handle).add();
        DoorNetwork.register(CHANNEL);
        BagNetwork.register(CHANNEL);
        EncyclopediaNetwork.register(CHANNEL);
        RetrievalBagNetwork.register(CHANNEL);
        OrchestraNetwork.register(CHANNEL);
        ScaleNetwork.register(CHANNEL);
        AdaptationNetwork.register(CHANNEL);
        MomotaroNetwork.register(CHANNEL);
        GravityPaintNetwork.register(CHANNEL);
        CHANNEL.messageBuilder(FlightInput.class, 0, NetworkDirection.PLAY_TO_SERVER)
                .encoder(FlightInput::encode).decoder(FlightInput::decode).consumerMainThread(FlightInput::handle).add();
        CHANNEL.messageBuilder(FlightState.class, 1, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(FlightState::encode).decoder(FlightState::decode).consumerMainThread(FlightState::handle).add();
    }
    public static void input(boolean pressed, ResourceLocation dimension, float strafe, float forward) {
        CHANNEL.sendToServer(new FlightInput(pressed, dimension, strafe, forward));
    }
    public static void state(ServerPlayer player, boolean active, double velocity, boolean correctVelocity) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> player),
                new FlightState(player.getId(), player.level().dimension().location(), active, velocity, correctVelocity,
                        dev.xiaoye.doraemon.gravitypaint.GravityManager.gravityOf(player).ordinal()));
    }
    public static void stateTo(ServerPlayer viewer, ServerPlayer subject, boolean active) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> viewer),
                new FlightState(subject.getId(), subject.level().dimension().location(), active, 0, false,
                        dev.xiaoye.doraemon.gravitypaint.GravityManager.gravityOf(subject).ordinal()));
    }
    public record FlightInput(boolean pressed, ResourceLocation dimension, float strafe, float forward) {
        static void encode(FlightInput packet, FriendlyByteBuf buf) {
            buf.writeBoolean(packet.pressed); buf.writeResourceLocation(packet.dimension);
            buf.writeFloat(packet.strafe); buf.writeFloat(packet.forward);
        }
        static FlightInput decode(FriendlyByteBuf buf) {
            return new FlightInput(buf.readBoolean(), buf.readResourceLocation(), buf.readFloat(), buf.readFloat());
        }
        static void handle(FlightInput packet, Supplier<NetworkEvent.Context> supplier) {
            ServerPlayer player = supplier.get().getSender();
            if (player != null && player.level().dimension().location().equals(packet.dimension))
                FlightController.input(player, packet.pressed, packet.strafe, packet.forward);
        }
    }
    public record FlightState(int entityId, ResourceLocation dimension, boolean active, double velocity, boolean correctVelocity, int gravity) {
        static void encode(FlightState packet, FriendlyByteBuf buf) {
            buf.writeVarInt(packet.entityId); buf.writeResourceLocation(packet.dimension);
            buf.writeBoolean(packet.active); buf.writeDouble(packet.velocity); buf.writeBoolean(packet.correctVelocity);
            buf.writeByte(packet.gravity);
        }
        static FlightState decode(FriendlyByteBuf buf) {
            return new FlightState(buf.readVarInt(), buf.readResourceLocation(), buf.readBoolean(), buf.readDouble(), buf.readBoolean(), buf.readByte());
        }
        static void handle(FlightState packet, Supplier<NetworkEvent.Context> supplier) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> TakeCopterClient.receive(packet));
        }
    }
    public static void airCannonShot(ServerPlayer player, net.minecraft.world.phys.Vec3 muzzle, net.minecraft.world.phys.Vec3 direction) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> player),
                new AirCannonShot(player.getId(), player.level().dimension().location(), muzzle, direction));
    }
    public record AirCannonShot(int entityId, ResourceLocation dimension, net.minecraft.world.phys.Vec3 muzzle, net.minecraft.world.phys.Vec3 direction) {
        static void encode(AirCannonShot packet, FriendlyByteBuf buf) {
            buf.writeVarInt(packet.entityId); buf.writeResourceLocation(packet.dimension);
            buf.writeDouble(packet.muzzle.x); buf.writeDouble(packet.muzzle.y); buf.writeDouble(packet.muzzle.z);
            buf.writeDouble(packet.direction.x); buf.writeDouble(packet.direction.y); buf.writeDouble(packet.direction.z);
        }
        static AirCannonShot decode(FriendlyByteBuf buf) {
            return new AirCannonShot(buf.readVarInt(), buf.readResourceLocation(),
                    new net.minecraft.world.phys.Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()),
                    new net.minecraft.world.phys.Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()));
        }
        static void handle(AirCannonShot packet, Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> dev.xiaoye.doraemon.client.aircannon.AirCannonClient.receive(packet));
        }
    }
    public static void shockGunShot(net.minecraft.world.entity.player.Player player, net.minecraft.world.phys.Vec3 from, net.minecraft.world.phys.Vec3 to, boolean applied) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> player),
                new ShockGunShot(player.getId(), player.level().dimension().location(), from, to, applied));
    }
    public record ShockGunShot(int shooterId, ResourceLocation dimension, net.minecraft.world.phys.Vec3 from, net.minecraft.world.phys.Vec3 to, boolean applied) {
        static void encode(ShockGunShot packet, FriendlyByteBuf buf) {
            buf.writeVarInt(packet.shooterId);
            buf.writeResourceLocation(packet.dimension);
            buf.writeDouble(packet.from.x); buf.writeDouble(packet.from.y); buf.writeDouble(packet.from.z);
            buf.writeDouble(packet.to.x); buf.writeDouble(packet.to.y); buf.writeDouble(packet.to.z);
            buf.writeBoolean(packet.applied);
        }
        static ShockGunShot decode(FriendlyByteBuf buf) {
            return new ShockGunShot(buf.readVarInt(), buf.readResourceLocation(),
                    new net.minecraft.world.phys.Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()),
                    new net.minecraft.world.phys.Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()),
                    buf.readBoolean());
        }
        static void handle(ShockGunShot packet, Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> dev.xiaoye.doraemon.client.shockgun.ShockGunClient.receive(packet));
        }
    }
    private GadgetNetwork() {}
    public static void tunnelTravel(int endpoint, net.minecraft.world.phys.Vec3 motion) {
        CHANNEL.sendToServer(new TunnelTravel(endpoint,motion));
    }
    public record TunnelTravel(int endpoint, net.minecraft.world.phys.Vec3 motion) {
        static void encode(TunnelTravel p,FriendlyByteBuf b) {b.writeVarInt(p.endpoint);b.writeDouble(p.motion.x);b.writeDouble(p.motion.y);b.writeDouble(p.motion.z);}
        static TunnelTravel decode(FriendlyByteBuf b) {return new TunnelTravel(b.readVarInt(),new net.minecraft.world.phys.Vec3(b.readDouble(),b.readDouble(),b.readDouble()));}
        static void handle(TunnelTravel packet,Supplier<NetworkEvent.Context> context) {
            var p=context.get().getSender();
            if(p!=null)dev.xiaoye.doraemon.throughring.TunnelService.travel(p,packet.endpoint,packet.motion);
        }
    }
}
