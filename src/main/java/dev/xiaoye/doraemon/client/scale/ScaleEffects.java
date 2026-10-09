package dev.xiaoye.doraemon.client.scale;

import dev.xiaoye.doraemon.scale.EntityScale;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Both lights use a short beam; the rings expand for growth and contract for shrinking.
 * Purely client side, driven by the size packets.
 */
public final class ScaleEffects {
    private static final int BURST_TICKS = 18;
    private static final int RING_PULSES = 3;
    private static final int RING_INTERVAL = 4;
    private static final int RING_TICKS = 8;
    private static final List<Beam> BEAMS = new ArrayList<>();
    private static final Map<Integer, Burst> BURSTS = new HashMap<>();

    public static void beam(Minecraft mc, int userId, int targetId) {
        BEAMS.add(new Beam(userId, targetId, mc.level.getGameTime()));
    }

    public static void burst(Minecraft mc, int entityId, boolean shrinking) {
        BURSTS.put(entityId, new Burst(mc.level.getGameTime(), shrinking));
    }

    public static void tick(Minecraft mc) {
        long now = mc.level.getGameTime();
        for (int i = BEAMS.size() - 1; i >= 0; i--) {
            Beam beam = BEAMS.get(i);
            long age = now - beam.startTick();
            if (age > EntityScale.BEAM_TICKS
                    || !(mc.level.getEntity(beam.userId()) instanceof LivingEntity shooter)
                    || !(mc.level.getEntity(beam.targetId()) instanceof LivingEntity subject)) {
                BEAMS.remove(i);
                continue;
            }
            if (shooter == subject) halo(mc, subject, age);
            else cone(mc, shooter, subject, age);
        }
        for (Iterator<Map.Entry<Integer, Burst>> it = BURSTS.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Integer, Burst> entry = it.next();
            long age = now - entry.getValue().startTick();
            if (age > BURST_TICKS || !(mc.level.getEntity(entry.getKey()) instanceof LivingEntity entity)) {
                it.remove();
                continue;
            }
            rings(mc, entity, age, entry.getValue().shrinking());
        }
    }

    /** Cone from the lamp mouth: narrow at the light, spreading towards the target, fading out. */
    private static void cone(Minecraft mc, LivingEntity shooter, LivingEntity subject, long age) {
        Vec3 start = muzzle(shooter);
        AABB box = subject.getBoundingBox();
        Vec3 end = new Vec3((box.minX + box.maxX) * 0.5D, box.minY + box.getYsize() * 0.55D, (box.minZ + box.maxZ) * 0.5D);
        Vec3 axis = end.subtract(start);
        double length = axis.length();
        if (length < 0.05D) return;
        axis = axis.scale(1.0D / length);
        Vec3 side = axis.cross(Math.abs(axis.y) > 0.9D ? new Vec3(0, 0, 1) : new Vec3(0, 1, 0)).normalize();
        Vec3 up = axis.cross(side);
        double spread = 1.0D + age * 0.18D;
        double lifetime = 1.0D - age / (double) EntityScale.BEAM_TICKS;
        int steps = (int) Math.ceil(length * 2.5D);
        RandomSource random = mc.level.random;
        for (int i = 0; i <= steps; i++) {
            double along = i / (double) steps;
            double radius = (0.05D + 0.28D * along * along) * spread;
            double angle = random.nextDouble() * Math.PI * 2.0D;
            double offset = radius * Math.sqrt(random.nextDouble());
            Vec3 point = start.add(axis.scale(along * length))
                    .add(side.scale(Math.cos(angle) * offset)).add(up.scale(Math.sin(angle) * offset));
            Vec3 drift = side.scale(Math.cos(angle) * 0.02D).add(up.scale(Math.sin(angle) * 0.02D));
            mc.level.addParticle(ParticleTypes.END_ROD, point.x, point.y, point.z, drift.x, drift.y, drift.z);
            if (i % 3 == 0 && random.nextDouble() < lifetime)
                mc.level.addParticle(ParticleTypes.ELECTRIC_SPARK, point.x, point.y, point.z, drift.x, drift.y, drift.z);
        }
        for (int i = 0; i < 4; i++) {
            double angle = random.nextDouble() * Math.PI * 2.0D;
            Vec3 point = start.add(side.scale(Math.cos(angle) * 0.08D)).add(up.scale(Math.sin(angle) * 0.08D));
            mc.level.addParticle(ParticleTypes.ELECTRIC_SPARK, point.x, point.y, point.z, axis.x * 0.05D, axis.y * 0.05D, axis.z * 0.05D);
        }
    }

    /** Self use: the lamp still fires, but the light wraps around the user instead of crossing the body. */
    private static void halo(Minecraft mc, LivingEntity entity, long age) {
        AABB box = entity.getBoundingBox();
        double radius = Math.max(box.getXsize(), box.getZsize()) * 0.5D + 0.3D;
        double height = box.getYsize();
        RandomSource random = mc.level.random;
        if (age == 0) {
            Vec3 muzzle = muzzle(entity);
            for (int i = 0; i < 6; i++) {
                mc.level.addParticle(ParticleTypes.ELECTRIC_SPARK, muzzle.x + random.nextGaussian() * 0.12D,
                        muzzle.y + random.nextGaussian() * 0.12D, muzzle.z + random.nextGaussian() * 0.12D, 0.0D, 0.02D, 0.0D);
            }
        }
        int points = 16;
        for (int i = 0; i < points; i++) {
            double angle = Math.PI * 2.0D * i / points + age * 0.35D;
            double x = entity.getX() + Math.cos(angle) * radius;
            double z = entity.getZ() + Math.sin(angle) * radius;
            double y = box.minY + height * random.nextDouble();
            double rise = 0.02D + random.nextDouble() * 0.03D;
            if (i % 3 == 0) mc.level.addParticle(ParticleTypes.ELECTRIC_SPARK, x, y, z, 0.0D, rise, 0.0D);
            else mc.level.addParticle(ParticleTypes.END_ROD, x, y, z, 0.0D, rise, 0.0D);
        }
    }

    /** Three expanding rings around the growing body: close, wider, fading. */
    private static void rings(Minecraft mc, LivingEntity entity, long age, boolean shrinking) {
        AABB box = entity.getBoundingBox();
        double half = Math.max(box.getXsize(), box.getZsize()) * 0.5D;
        double centerY = box.minY + box.getYsize() * 0.5D;
        RandomSource random = mc.level.random;
        for (int pulse = 0; pulse < RING_PULSES; pulse++) {
            long pulseAge = age - (long) pulse * RING_INTERVAL;
            if (pulseAge < 0 || pulseAge > RING_TICKS) continue;
            double progress = pulseAge / (double) RING_TICKS;
            double radius = (half + 0.25D) * (shrinking ? 1.6D - 0.75D * progress : 0.85D + 0.75D * progress);
            double y = centerY + (progress - 0.5D) * 0.4D;
            int points = net.minecraft.util.Mth.clamp((int) (radius * 10.0D), 12, 40);
            for (int i = 0; i < points; i++) {
                double angle = Math.PI * 2.0D * i / points + pulse * 0.4D;
                double x = entity.getX() + Math.cos(angle) * radius;
                double z = entity.getZ() + Math.sin(angle) * radius;
                double vx = Math.cos(angle) * 0.02D * (0.5D + progress);
                double vz = Math.sin(angle) * 0.02D * (0.5D + progress);
                if (pulse == 0) mc.level.addParticle(ParticleTypes.END_ROD, x, y, z, vx, 0.01D, vz);
                else if (random.nextFloat() < 0.7F) mc.level.addParticle(ParticleTypes.ELECTRIC_SPARK, x, y, z, vx, 0.01D, vz);
            }
        }
    }

    /** Where the beam leaves the hand: the lamp follows the body, so the offset scales with the user. */
    private static Vec3 muzzle(LivingEntity shooter) {
        float scale = ClientScale.scaleOf(shooter.getId(), 0.0F);
        Vec3 look = shooter.getViewVector(1.0F);
        Vec3 side = look.cross(new Vec3(0, 1, 0));
        side = side.lengthSqr() < 1.0E-4D ? new Vec3(1, 0, 0) : side.normalize();
        double lateral = shooter.getMainArm() == HumanoidArm.RIGHT ? 0.33D : -0.33D;
        return shooter.getEyePosition()
                .add(look.scale(0.55D * scale))
                .add(side.scale(lateral * scale))
                .add(0.0D, -0.26D * scale, 0.0D);
    }

    public static void clear() {
        BEAMS.clear();
        BURSTS.clear();
    }

    public static void forget(int entityId) {
        BEAMS.removeIf(beam -> beam.userId() == entityId || beam.targetId() == entityId);
        BURSTS.remove(entityId);
    }

    private record Beam(int userId, int targetId, long startTick) {}
    private record Burst(long startTick, boolean shrinking) {}

    private ScaleEffects() {}
}
