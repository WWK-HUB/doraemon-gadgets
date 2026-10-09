package dev.xiaoye.doraemon.client.adaptation;

import dev.xiaoye.doraemon.adaptationlight.AdaptationTuning;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.List;

/**
 * 适应灯的视觉：灯口到目标的青白色扫描光束，加上从目标脚底升到头顶的青绿色光环。
 * 完全跟随实体当前的实际尺寸（放大灯把目标放大到 8x 时，光环也跟着变大）。
 */
public final class AdaptationEffects {
    private static final List<Beam> BEAMS = new ArrayList<>();

    public static void scan(Minecraft mc, int userId, int targetId) {
        BEAMS.add(new Beam(userId, targetId, mc.level.getGameTime()));
    }

    public static void tick(Minecraft mc) {
        long now = mc.level.getGameTime();
        for (int i = BEAMS.size() - 1; i >= 0; i--) {
            Beam beam = BEAMS.get(i);
            long age = now - beam.startTick();
            if (age > AdaptationTuning.SCAN_TICKS
                    || !(mc.level.getEntity(beam.userId()) instanceof LivingEntity user)
                    || !(mc.level.getEntity(beam.targetId()) instanceof LivingEntity target)) {
                BEAMS.remove(i);
                continue;
            }
            if (user == target) {
                // 对自己使用：灯口闪一下就直接从脚底向上扫描，光束不拐弯。
                muzzleFlash(mc, user, age);
            } else if (age <= AdaptationTuning.BEAM_TICKS) {
                cone(mc, user, target, age);
            }
            bodyScan(mc, target, age);
        }
    }

    /** 灯口到目标的一束短光：越靠近目标越发散，随年龄淡出。 */
    private static void cone(Minecraft mc, LivingEntity shooter, LivingEntity subject, long age) {
        Vec3 start = muzzle(shooter);
        AABB box = subject.getBoundingBox();
        Vec3 end = new Vec3((box.minX + box.maxX) * 0.5D, box.minY + box.getYsize() * 0.55D,
                (box.minZ + box.maxZ) * 0.5D);
        Vec3 axis = end.subtract(start);
        double length = axis.length();
        if (length < 0.05D) return;
        axis = axis.scale(1.0D / length);
        Vec3 side = axis.cross(Math.abs(axis.y) > 0.9D ? new Vec3(0, 0, 1) : new Vec3(0, 1, 0)).normalize();
        Vec3 up = axis.cross(side);
        double spread = 1.0D + age * 0.18D;
        double fade = 1.0D - age / (double) AdaptationTuning.BEAM_TICKS;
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
            if (i % 3 == 0 && random.nextDouble() < fade)
                mc.level.addParticle(ParticleTypes.END_ROD, point.x, point.y, point.z, drift.x, drift.y, drift.z);
            else
                mc.level.addParticle(ParticleTypes.SOUL_FIRE_FLAME, point.x, point.y, point.z, drift.x, drift.y, drift.z);
        }
    }

    /** 灯口闪一下：告诉自己「灯响了」，不朝外发射光束。 */
    private static void muzzleFlash(Minecraft mc, LivingEntity user, long age) {
        if (age > 3) return;
        Vec3 muzzle = muzzle(user);
        RandomSource random = mc.level.random;
        float size = Math.max(1.0F, user.getBbHeight() / 1.8F);
        for (int i = 0; i < 6; i++) {
            mc.level.addParticle(ParticleTypes.ELECTRIC_SPARK,
                    muzzle.x + random.nextGaussian() * 0.12D * size,
                    muzzle.y + random.nextGaussian() * 0.12D * size,
                    muzzle.z + random.nextGaussian() * 0.12D * size,
                    0.0D, 0.02D, 0.0D);
        }
        mc.level.addParticle(ParticleTypes.END_ROD, muzzle.x, muzzle.y, muzzle.z, 0.0D, 0.02D, 0.0D);
    }

    /** 身体扫描：青绿色光环从脚底升到头顶，到顶后向外消散。 */
    private static void bodyScan(Minecraft mc, LivingEntity entity, long age) {
        AABB box = entity.getBoundingBox();
        float progress = Mth.clamp(age / (float) AdaptationTuning.SCAN_TICKS, 0.0F, 1.0F);
        // 光环半径和高度都取自实体当前的外框，放大后的目标也一致。
        double radius = Math.max(box.getXsize(), box.getZsize()) * 0.5D + 0.15D;
        double y = box.minY + box.getYsize() * progress;
        int points = Mth.clamp((int) (radius * 12.0D), 14, 48);
        RandomSource random = mc.level.random;
        for (int i = 0; i < points; i++) {
            double angle = Math.PI * 2.0D * i / points + progress * 1.5D;
            double x = entity.getX() + Math.cos(angle) * radius;
            double z = entity.getZ() + Math.sin(angle) * radius;
            if (i % 4 == 0) mc.level.addParticle(ParticleTypes.END_ROD, x, y, z, 0.0D, 0.01D, 0.0D);
            else mc.level.addParticle(ParticleTypes.SOUL_FIRE_FLAME, x, y, z, 0.0D, 0.01D, 0.0D);
        }
        if (progress > 0.85F) {
            for (int i = 0; i < 6; i++) {
                mc.level.addParticle(ParticleTypes.END_ROD,
                        entity.getX() + random.nextGaussian() * radius * 0.6D,
                        box.maxY + random.nextDouble() * 0.3D,
                        entity.getZ() + random.nextGaussian() * radius * 0.6D,
                        0.0D, 0.03D, 0.0D);
            }
        }
    }

    /** 灯口位置：随持有者体型变化，和放大灯的光束起点一致。 */
    private static Vec3 muzzle(LivingEntity shooter) {
        float scale = dev.xiaoye.doraemon.client.scale.ClientScale.scaleOf(shooter.getId(), 0.0F);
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
    }

    public static void forget(int entityId) {
        BEAMS.removeIf(beam -> beam.userId() == entityId || beam.targetId() == entityId);
    }

    private record Beam(int userId, int targetId, long startTick) {}

    private AdaptationEffects() {}
}
