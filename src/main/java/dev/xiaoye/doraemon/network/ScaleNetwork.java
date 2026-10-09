package dev.xiaoye.doraemon.network;

import dev.xiaoye.doraemon.client.scale.ClientScale;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;
import java.util.function.Supplier;

/** Size sync of the entity scale system: the size state itself plus the beam trigger. */
public final class ScaleNetwork {
    private static SimpleChannel channel;

    public static void register(SimpleChannel shared) {
        channel = shared;
        shared.messageBuilder(EntityScaleMessage.class, 15, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(EntityScaleMessage::encode).decoder(EntityScaleMessage::decode).consumerMainThread(EntityScaleMessage::handle).add();
        shared.messageBuilder(BeamMessage.class, 16, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(BeamMessage::encode).decoder(BeamMessage::decode).consumerMainThread(BeamMessage::handle).add();
    }

    public static void scale(Entity subject, float from, float to) {
        channel.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> subject),
                new EntityScaleMessage(subject.getId(), subject.level().dimension().location(), from, to));
    }

    public static void scaleTo(ServerPlayer viewer, Entity subject, float from, float to) {
        channel.send(PacketDistributor.PLAYER.with(() -> viewer),
                new EntityScaleMessage(subject.getId(), subject.level().dimension().location(), from, to));
    }

    public static void beam(Entity user, Entity target) {
        channel.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> user),
                new BeamMessage(user.getId(), target.getId(), user.level().dimension().location()));
    }

    public record EntityScaleMessage(int entityId, ResourceLocation dimension, float from, float to) {
        static void encode(EntityScaleMessage p, FriendlyByteBuf b) {
            b.writeVarInt(p.entityId); b.writeResourceLocation(p.dimension); b.writeFloat(p.from); b.writeFloat(p.to);
        }
        static EntityScaleMessage decode(FriendlyByteBuf b) {
            return new EntityScaleMessage(b.readVarInt(), b.readResourceLocation(), b.readFloat(), b.readFloat());
        }
        static void handle(EntityScaleMessage p, Supplier<NetworkEvent.Context> c) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientScale.receive(p));
        }
    }

    public record BeamMessage(int userId, int targetId, ResourceLocation dimension) {
        static void encode(BeamMessage p, FriendlyByteBuf b) {
            b.writeVarInt(p.userId); b.writeVarInt(p.targetId); b.writeResourceLocation(p.dimension);
        }
        static BeamMessage decode(FriendlyByteBuf b) {
            return new BeamMessage(b.readVarInt(), b.readVarInt(), b.readResourceLocation());
        }
        static void handle(BeamMessage p, Supplier<NetworkEvent.Context> c) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientScale.receive(p));
        }
    }

    private ScaleNetwork() {}
}
