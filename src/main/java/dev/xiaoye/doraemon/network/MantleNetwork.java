package dev.xiaoye.doraemon.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractHurtingProjectile;
import net.minecraft.world.phys.Vec3;
import java.util.UUID;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.*;
import net.minecraftforge.network.simple.SimpleChannel;

/** Server-to-client cosmetics only; use requests already use vanilla's authenticated item interaction. */
public final class MantleNetwork {
    private static SimpleChannel channel;
    public record Swing(ResourceLocation dimension, int playerId, InteractionHand hand, boolean active) {
        void write(FriendlyByteBuf buf) { buf.writeResourceLocation(dimension); buf.writeVarInt(playerId); buf.writeEnum(hand); buf.writeBoolean(active); }
        static Swing read(FriendlyByteBuf buf) { return new Swing(buf.readResourceLocation(), buf.readVarInt(), buf.readEnum(InteractionHand.class), buf.readBoolean()); }
    }
    public record FireballDirection(ResourceLocation dimension, int entityId, UUID uuid, Vec3 velocity, Vec3 power) {
        void write(FriendlyByteBuf buf) {
            buf.writeResourceLocation(dimension); buf.writeVarInt(entityId); buf.writeUUID(uuid);
            buf.writeDouble(velocity.x); buf.writeDouble(velocity.y); buf.writeDouble(velocity.z);
            buf.writeDouble(power.x); buf.writeDouble(power.y); buf.writeDouble(power.z);
        }
        static FireballDirection read(FriendlyByteBuf buf) {
            return new FireballDirection(buf.readResourceLocation(),buf.readVarInt(),buf.readUUID(),
                    new Vec3(buf.readDouble(),buf.readDouble(),buf.readDouble()),new Vec3(buf.readDouble(),buf.readDouble(),buf.readDouble()));
        }
    }
    public static void register(SimpleChannel shared) {
        channel = shared;
        shared.messageBuilder(Swing.class, 33, NetworkDirection.PLAY_TO_CLIENT).encoder(Swing::write).decoder(Swing::read)
                .consumerMainThread((packet, context) -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                        () -> () -> dev.xiaoye.doraemon.client.hirarimantle.MantleClient.receive(packet))).add();
        shared.messageBuilder(FireballDirection.class, 34, NetworkDirection.PLAY_TO_CLIENT).encoder(FireballDirection::write).decoder(FireballDirection::read)
                .consumerMainThread((packet, context) -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                        () -> () -> dev.xiaoye.doraemon.client.hirarimantle.MantleClient.redirect(packet))).add();
    }
    public static void animate(Player player, InteractionHand hand, boolean active) {
        if (player instanceof net.minecraft.server.level.ServerPlayer serverPlayer)
            channel.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> serverPlayer),
                    new Swing(player.level().dimension().location(), player.getId(), hand, active));
    }
    public static void redirect(AbstractHurtingProjectile fireball) {
        channel.send(PacketDistributor.TRACKING_ENTITY.with(() -> fireball), new FireballDirection(
                fireball.level().dimension().location(), fireball.getId(), fireball.getUUID(), fireball.getDeltaMovement(),
                new Vec3(fireball.xPower, fireball.yPower, fireball.zPower)));
    }
    private MantleNetwork() {}
}
