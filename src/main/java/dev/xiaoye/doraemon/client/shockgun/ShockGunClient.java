package dev.xiaoye.doraemon.client.shockgun;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.network.GadgetNetwork;
import dev.xiaoye.doraemon.shockgun.ShockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/** 休克枪的客户端表现：蓝白光束 + 枪口/命中电火花。命中判定完全由服务端决定。 */
@Mod.EventBusSubscriber(modid = DoraemonGadgets.MOD_ID, value = Dist.CLIENT)
public final class ShockGunClient {
    private static final int BEAM_LIFETIME_TICKS = 6;
    private static final List<Beam> BEAMS = new ArrayList<>();
    private static ClientLevel lastLevel;

    private record Beam(Vec3 from, Vec3 to, long expiresAt, boolean applied) {
    }

    public static void receive(GadgetNetwork.ShockGunShot packet) {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null || !level.dimension().location().equals(packet.dimension())) {
            return;
        }
        if (level != lastLevel) {
            BEAMS.clear();
            lastLevel = level;
        }
        Vec3 muzzle = packet.from();
        if (level.getEntity(packet.shooterId()) instanceof Player shooter) {
            Vec3 direction = packet.to().subtract(packet.from()).normalize();
            Vec3 right = new Vec3(-Math.cos(Math.toRadians(shooter.getYRot())), 0,
                    -Math.sin(Math.toRadians(shooter.getYRot())));
            Vec3 up = right.cross(direction).normalize();
            boolean firstPerson = shooter == minecraft.player && minecraft.options.getCameraType().isFirstPerson();
            double hand = shooter.getMainArm() == HumanoidArm.RIGHT ? 1 : -1;
            double distance = Math.min(1, packet.from().distanceTo(packet.to()));
            muzzle = packet.from().add(direction.scale(0.65D * distance))
                    .add(right.scale(0.32D * hand * distance)).subtract(up.scale((firstPerson ? 0.24D : 0.8D) * distance));
            // Clip the cosmetic offset too, so a nearby wall cannot put the muzzle on its far side.
            var clip = level.clip(new net.minecraft.world.level.ClipContext(packet.from(), muzzle,
                    net.minecraft.world.level.ClipContext.Block.COLLIDER,
                    net.minecraft.world.level.ClipContext.Fluid.NONE, shooter));
            if (clip.getType() != net.minecraft.world.phys.HitResult.Type.MISS) muzzle = clip.getLocation();
        }
        BEAMS.add(new Beam(muzzle, packet.to(), level.getGameTime() + BEAM_LIFETIME_TICKS, packet.applied()));
        Vec3 forward = packet.to().subtract(muzzle).normalize();
        for (int i = 0; i < 2; i++) {
            var spark = minecraft.particleEngine.createParticle(ParticleTypes.ELECTRIC_SPARK, muzzle.x, muzzle.y, muzzle.z,
                    forward.x * 0.08D, forward.y * 0.08D, forward.z * 0.08D);
            if (spark != null) {
                spark.scale(0.25F);
                spark.setColor(0.65F, 0.87F, 1.0F);
            }
        }
        spawnImpact(level, packet.to(), packet.applied());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onInput(MovementInputUpdateEvent event) {
        if (!ShockState.isShocked(event.getEntity())) return;
        var input = event.getInput();
        input.leftImpulse = 0;
        input.forwardImpulse = 0;
        input.up = input.down = input.left = input.right = input.jumping = input.shiftKeyDown = false;
        event.getEntity().setSprinting(false);
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        BEAMS.clear();
        lastLevel = null;
    }

    private static void spawnImpact(ClientLevel level, Vec3 at, boolean applied) {
        RandomSource random = level.getRandom();
        int count = applied ? 9 : 4;
        for (int i = 0; i < count; i++) {
            level.addParticle(ParticleTypes.ELECTRIC_SPARK,
                    at.x + (random.nextDouble() - 0.5D) * 0.55D,
                    at.y + (random.nextDouble() - 0.5D) * 0.55D,
                    at.z + (random.nextDouble() - 0.5D) * 0.55D,
                    (random.nextDouble() - 0.5D) * 0.28D,
                    (random.nextDouble() - 0.5D) * 0.28D,
                    (random.nextDouble() - 0.5D) * 0.28D);
        }
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null) {
            BEAMS.clear();
            return;
        }
        if (level != lastLevel) {
            BEAMS.clear();
            lastLevel = level;
        }
        long now = level.getGameTime();
        BEAMS.removeIf(beam -> beam.expiresAt() <= now);
        if (BEAMS.isEmpty()) {
            return;
        }
        PoseStack pose = event.getPoseStack();
        Vec3 camera = event.getCamera().getPosition();
        pose.pushPose();
        pose.translate(-camera.x, -camera.y, -camera.z);
        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        VertexConsumer consumer = buffers.getBuffer(RenderType.lightning());
        for (Beam beam : BEAMS) {
            float fade = Math.max(0, Math.min(1.0F, (beam.expiresAt() - now - event.getPartialTick()) / BEAM_LIFETIME_TICKS));
            draw(pose, consumer, beam.from(), beam.to(), 0.025D, 0.42F, 0.78F, 1.0F, 0.5F * fade);
            draw(pose, consumer, beam.from(), beam.to(), 0.009D, 0.88F, 0.97F, 1.0F, 0.9F * fade);
        }
        buffers.endBatch(RenderType.lightning());
        pose.popPose();
    }

    private static void draw(PoseStack pose, VertexConsumer consumer, Vec3 from, Vec3 to,
                             double width, float red, float green, float blue, float alpha) {
        Vec3 axis = to.subtract(from);
        if (axis.lengthSqr() < 1.0E-6D) {
            return;
        }
        Vec3 direction = axis.normalize();
        Vec3 reference = Math.abs(direction.y) > 0.99D ? new Vec3(1.0D, 0.0D, 0.0D) : new Vec3(0.0D, 1.0D, 0.0D);
        Vec3 side = direction.cross(reference).normalize().scale(width);
        Vec3 up = direction.cross(side).normalize().scale(width);
        quad(pose, consumer, from.subtract(side), from.add(side), to.add(side), to.subtract(side), red, green, blue, alpha);
        quad(pose, consumer, from.subtract(up), from.add(up), to.add(up), to.subtract(up), red, green, blue, alpha);
    }

    private static void quad(PoseStack pose, VertexConsumer consumer, Vec3 a, Vec3 b, Vec3 c, Vec3 d,
                             float red, float green, float blue, float alpha) {
        Matrix4f matrix = pose.last().pose();
        consumer.vertex(matrix, (float) a.x, (float) a.y, (float) a.z).color(red, green, blue, alpha).endVertex();
        consumer.vertex(matrix, (float) b.x, (float) b.y, (float) b.z).color(red, green, blue, alpha).endVertex();
        consumer.vertex(matrix, (float) c.x, (float) c.y, (float) c.z).color(red, green, blue, alpha).endVertex();
        consumer.vertex(matrix, (float) d.x, (float) d.y, (float) d.z).color(red, green, blue, alpha).endVertex();
    }

    private ShockGunClient() {
    }
}
