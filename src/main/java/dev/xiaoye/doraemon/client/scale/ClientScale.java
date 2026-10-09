package dev.xiaoye.doraemon.client.scale;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.xiaoye.doraemon.network.ScaleNetwork;
import dev.xiaoye.doraemon.scale.EntityScale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.client.event.RenderHandEvent;
import java.util.HashMap;
import java.util.Map;

/**
 * Client mirror of the server's size state. Every client keeps one animation per entity and ramps
 * it with the same easing, so all viewers see the same size without per-tick packets.
 */
public final class ClientScale {
    private static final Map<Integer, EntityScale.Animation> ANIMATIONS = new HashMap<>();
    private static final Map<Integer, Float> APPLIED = new HashMap<>();
    private static ClientLevel currentLevel;

    /** Animated multiplier; the last animation of an entity stays as its stored size. */
    public static float scaleOf(int entityId, float partialTick) {
        EntityScale.Animation animation = ANIMATIONS.get(entityId);
        if (animation == null) return 1.0F;
        Minecraft mc = Minecraft.getInstance();
        long now = mc.level == null ? animation.startTick() : mc.level.getGameTime();
        return animation.scaleAt(now, partialTick);
    }

    public static float scaleOf(Entity entity, float partialTick) {
        return scaleOf(entity.getId(), partialTick);
    }

    /**
     * Final multiplier synced by the server (the animation target). Jump scaling must use this
     * instead of the mid-ramp value, or the client would predict a different height than the server.
     */
    public static float targetScale(Entity entity) {
        EntityScale.Animation animation = ANIMATIONS.get(entity.getId());
        return animation == null ? 1.0F : animation.to();
    }

    public static void receive(ScaleNetwork.EntityScaleMessage packet) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !mc.level.dimension().location().equals(packet.dimension())) return;
        ensureLevel(mc);
        ANIMATIONS.put(packet.entityId(), new EntityScale.Animation(packet.from(), packet.to(), mc.level.getGameTime()));
        APPLIED.remove(packet.entityId());
        // Only a real change gets the growth rings; a late-join sync must not look like a pulse.
        if (Math.abs(packet.from() - packet.to()) > 0.0001F)
            ScaleEffects.burst(mc, packet.entityId(), packet.to() < packet.from());
        if (mc.level.getEntity(packet.entityId()) instanceof LivingEntity entity) entity.refreshDimensions();
    }

    public static void receive(ScaleNetwork.BeamMessage packet) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !mc.level.dimension().location().equals(packet.dimension())) return;
        ensureLevel(mc);
        ScaleEffects.beam(mc, packet.userId(), packet.targetId());
    }

    /** Rebuilds the box of every entity whose animated size moved since the last tick, then runs the effects. */
    public static void tick(Minecraft mc) {
        ensureLevel(mc);
        if (mc.level == null) return;
        long now = mc.level.getGameTime();
        for (Map.Entry<Integer, EntityScale.Animation> entry : ANIMATIONS.entrySet()) {
            float scale = entry.getValue().scaleAt(now, 0.0F);
            Float applied = APPLIED.get(entry.getKey());
            if (applied != null && Math.abs(applied - scale) < 0.0005F) continue;
            if (mc.level.getEntity(entry.getKey()) instanceof LivingEntity entity) {
                entity.refreshDimensions();
                APPLIED.put(entry.getKey(), scale);
            }
        }
        ScaleEffects.tick(mc);
    }

    /**
     * Grows the first-person hand and whatever it holds around the hand anchor, so a large player
     * sees larger hands instead of an arm covering the screen. The anchor is the offset vanilla
     * uses to place the hand in front of the camera.
     */
    public static void firstPerson(RenderHandEvent event, LocalPlayer player) {
        boolean right = player.getMainArm() == HumanoidArm.RIGHT;
        applyHandScale(event.getPoseStack(), scaleOf(player, event.getPartialTick()),
                right ? 0.56D : -0.56D, -0.52D, -0.72D);
    }

    /** Damped on purpose: hands grow with the body, but much slower than the body itself. */
    public static void applyHandScale(PoseStack pose, float entityScale, double x, double y, double z) {
        float factor = 1.0F + (entityScale - 1.0F) * 0.10F;
        if (Math.abs(factor - 1.0F) <= 0.0001F) return;
        pose.translate(x, y, z);
        pose.scale(factor, factor, factor);
        pose.translate(-x, -y, -z);
    }

    public static void clear() {
        ANIMATIONS.clear();
        APPLIED.clear();
        ScaleEffects.clear();
        currentLevel = null;
    }

    public static void forget(int entityId) {
        ANIMATIONS.remove(entityId);
        APPLIED.remove(entityId);
        ScaleEffects.forget(entityId);
    }

    private static void ensureLevel(Minecraft mc) {
        if (mc.level == currentLevel) return;
        clear();
        currentLevel = mc.level;
    }

    private ClientScale() {}
}
