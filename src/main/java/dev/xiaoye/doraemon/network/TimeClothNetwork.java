package dev.xiaoye.doraemon.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.*;
import net.minecraftforge.network.simple.SimpleChannel;

/** Only accepted visual results travel here; equipment requests use the vanilla menu protocol. */
public final class TimeClothNetwork {
    private static SimpleChannel channel;
    public record Animation(ResourceLocation dimension, Vec3 center, float size, boolean forward) {
        void write(FriendlyByteBuf b) { b.writeResourceLocation(dimension); b.writeDouble(center.x); b.writeDouble(center.y); b.writeDouble(center.z); b.writeFloat(size); b.writeBoolean(forward); }
        static Animation read(FriendlyByteBuf b) { return new Animation(b.readResourceLocation(), new Vec3(b.readDouble(), b.readDouble(), b.readDouble()), b.readFloat(), b.readBoolean()); }
    }
    public static void register(SimpleChannel shared) {
        channel = shared;
        shared.messageBuilder(Animation.class, 32, NetworkDirection.PLAY_TO_CLIENT).encoder(Animation::write).decoder(Animation::read)
                .consumerMainThread((p,c) -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> dev.xiaoye.doraemon.client.timecloth.TimeClothClient.receive(p))).add();
    }
    public static void animate(ServerLevel level, Vec3 center, float size, boolean forward) {
        channel.send(PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(center.x, center.y, center.z, 32, level.dimension())),
                new Animation(level.dimension().location(), center, Math.max(.5F, Math.min(8, size)), forward));
        level.playSound(null, net.minecraft.core.BlockPos.containing(center), net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_CHIME,
                net.minecraft.sounds.SoundSource.PLAYERS, .35F, forward ? 1.35F : .75F);
    }
    private TimeClothNetwork() {}
}
