package dev.xiaoye.doraemon.scale;

import dev.xiaoye.doraemon.network.ScaleNetwork;
import dev.xiaoye.doraemon.registry.GadgetRegistry;
import net.minecraft.network.chat.Component;
import dev.xiaoye.doraemon.sound.DelayedSounds;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Server side of the entity scale system: validates every pulse, changes the target by one
 * stored step, keeps the physical box in sync with the animation and mirrors the
 * result to every client that can see the entity. Clients never decide a size themselves.
 */
public final class ScaleService {
    /** Entities whose parts or abilities cannot be resized safely are refused instead of half-working. */
    private static final Set<EntityType<?>> UNSUPPORTED = Set.of(EntityType.ENDER_DRAGON, EntityType.WITHER);
    private static final Map<LivingEntity, EntityScale.Animation> ANIMATIONS = new WeakHashMap<>();

    /** Ordinary right-click path: Shift acts on the user, otherwise the crosshair target is used. */
    public static void fire(Player user) {
        if (!(user.level() instanceof ServerLevel) || !user.isAlive() || user.isSpectator()) return;
        boolean shrinking = user.getMainHandItem().is(GadgetRegistry.SHRINKING_LIGHT.get());
        if (!shrinking && !user.getMainHandItem().is(GadgetRegistry.ENLARGING_LIGHT.get())) return;
        if (user.getCooldowns().isOnCooldown(user.getMainHandItem().getItem())) return;
        if (user.isShiftKeyDown()) {
            resize(user, user, shrinking);
            return;
        }
        LivingEntity target = pick(user);
        if (target == null) {
            // Nothing was hit: no size change at all, only a quiet failure cue.
            sound(user.level(), user.getX(), user.getEyeY(), user.getZ(), SoundEvents.DISPENSER_FAIL, 0.3F, 1.4F);
            return;
        }
        resize(user, target, shrinking);
    }

    /** The crosshair must actually hit an entity; the beam is walled off by blocks and capped by range. */
    public static LivingEntity pick(LivingEntity shooter) {
        return pick(shooter, EntityScale.RANGE);
    }

    /** The same aiming check with a caller-provided range, shared with the adaptation light. */
    public static LivingEntity pick(LivingEntity shooter, double range) {
        Level level = shooter.level();
        Vec3 eye = shooter.getEyePosition();
        Vec3 look = shooter.getViewVector(1.0F);
        Vec3 end = eye.add(look.scale(range));
        BlockHitResult wall = level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, shooter));
        double limit = wall.getType() == HitResult.Type.MISS ? range : eye.distanceTo(wall.getLocation());
        AABB search = shooter.getBoundingBox().expandTowards(look.scale(range)).inflate(1.0D);
        LivingEntity best = null;
        double bestDistance = limit;
        for (Entity candidate : level.getEntities(shooter, search, entity -> entity.isPickable() && entity != shooter)) {
            // 死亡的尸体在移除前仍然是 pickable，不能当作放大目标，否则会挡住后面的生物。
            if (!(candidate instanceof LivingEntity living) || !living.isAlive()) continue;
            Optional<Vec3> hit = candidate.getBoundingBox().inflate(0.25D).clip(eye, end);
            if (hit.isEmpty()) continue;
            double distance = eye.distanceTo(hit.get());
            if (distance < bestDistance) {
                bestDistance = distance;
                best = living;
            }
        }
        return best;
    }

    /** One enlarging pulse. */
    public static void enlarge(Player user, LivingEntity target) {
        resize(user, target, false);
    }

    /** One shrinking pulse. */
    public static void shrink(Player user, LivingEntity target) {
        resize(user, target, true);
    }

    private static void resize(Player user, LivingEntity target, boolean shrinking) {
        if (!(user.level() instanceof ServerLevel) || target.level() != user.level()
                || !user.isAlive() || user.isSpectator()) return;
        var light = shrinking ? GadgetRegistry.SHRINKING_LIGHT.get() : GadgetRegistry.ENLARGING_LIGHT.get();
        if (!user.getMainHandItem().is(light) || user.getCooldowns().isOnCooldown(light)) return;
        String prefix = shrinking ? "message.doraemon_gadgets.shrinking_light." : "message.doraemon_gadgets.enlarging_light.";
        if (!isSupported(target)) {
            message(user, prefix + "unsupported", null);
            sound(user.level(), user.getX(), user.getEyeY(), user.getZ(), SoundEvents.DISPENSER_FAIL, 0.3F, 1.0F);
            return;
        }
        int current = EntityScale.level(target);
        if (shrinking ? current <= EntityScale.MIN_SHRINK_LEVEL : current >= EntityScale.MAX_LEVEL) {
            message(user, prefix + "limit", sizeText(current));
            sound(user.level(), user.getX(), user.getEyeY(), user.getZ(), SoundEvents.DISPENSER_FAIL, 0.35F, 1.6F);
            return;
        }
        int next = current + (shrinking ? -1 : 1);
        if (!shrinking && !hasRoom(target, next)) {
            message(user, prefix + "no_space", null);
            sound(user.level(), user.getX(), user.getEyeY(), user.getZ(), SoundEvents.DISPENSER_FAIL, 0.35F, 0.7F);
            return;
        }
        float from = scaleOf(target);
        EntityScale.setLevel(target, next);
        // 体型属性联动：移动速度、跳跃、跨步高度都跟着新的最终倍率重算一次。
        ScaleAttributes.apply(target);
        ANIMATIONS.put(target, new EntityScale.Animation(from, EntityScale.multiplier(next), target.level().getGameTime()));
        target.refreshDimensions();
        ScaleNetwork.scale(target, from, EntityScale.multiplier(next));
        ScaleNetwork.beam(user, target);
        message(user, prefix + (target == user ? "self" : "target"), sizeText(next));
        user.getCooldowns().addCooldown(light, EntityScale.COOLDOWN_TICKS);
        sound(user.level(), user.getX(), user.getEyeY() - 0.2D, user.getZ(), SoundEvents.CONDUIT_ACTIVATE, 0.7F, shrinking ? 1.2F : 1.6F);
        playScaleSounds(target, shrinking);
        dev.xiaoye.doraemon.equipment.GadgetDurability.use(user.getMainHandItem(), user, 1,
                p -> p.broadcastBreakEvent(net.minecraft.world.InteractionHand.MAIN_HAND));
    }

    private static String sizeText(int level) {
        return level >= EntityScale.MIN_LEVEL ? level + "x" : "1/" + (2 - level) + "x";
    }

    /** Predicts the next stage's bounding box at the entity's own position; blocks are never removed for it. */
    public static boolean hasRoom(LivingEntity target, int level) {
        // Use the live dimensions so other size contributions participate in the safety check.
        float own = Math.max(0.0001F, scaleOf(target));
        EntityDimensions base = EntityDimensions.scalable(target.getBbWidth() / own, target.getBbHeight() / own);
        float multiplier = EntityScale.multiplier(level);
        AABB grown = EntityDimensions.scalable(base.width * multiplier, base.height * multiplier).makeBoundingBox(target.position());
        if (target instanceof Player player) grown = dev.xiaoye.doraemon.gravitypaint.GravityPlayerGeometry.box(
                player.position(), dev.xiaoye.doraemon.gravitypaint.GravityManager.gravityOf(player),
                base.width * multiplier, base.height * multiplier);
        return target.level().noCollision(target, grown);
    }

    public static boolean isSupported(LivingEntity target) {
        return target.isAlive() && !target.isRemoved() && !target.isSpectator() && !target.isMultipartEntity()
                && !target.getType().is(dev.xiaoye.doraemon.compat.CompatTags.SCALE_DENIED) && !UNSUPPORTED.contains(target.getType());
    }

    /** Animated multiplier in use right now, or the stored level when nothing is ramping. */
    public static float scaleOf(LivingEntity entity) {
        EntityScale.Animation animation = ANIMATIONS.get(entity);
        return animation == null ? EntityScale.multiplier(EntityScale.level(entity)) : animation.scaleAt(entity.level().getGameTime(), 0.0F);
    }

    /** Keeps the collision box, eye height and picking box moving with the ramp. */
    public static void tickAnimation(LivingEntity entity) {
        EntityScale.Animation animation = ANIMATIONS.get(entity);
        if (animation == null) return;
        entity.refreshDimensions();
        if (animation.finished(entity.level().getGameTime())) ANIMATIONS.remove(entity);
    }

    /** Sends the state that already applies, so a fresh viewer starts at the right size. */
    public static void sync(ServerPlayer viewer, LivingEntity subject) {
        float scale = scaleOf(subject);
        int level = EntityScale.level(subject);
        if (scale == 1.0F && level == EntityScale.MIN_LEVEL) return;
        ScaleNetwork.scaleTo(viewer, subject, scale, level);
    }

    private static void playScaleSounds(LivingEntity target, boolean shrinking) {
        ServerLevel level = (ServerLevel) target.level();
        double x = target.getX();
        double y = target.getY() + target.getBbHeight() * 0.5D;
        double z = target.getZ();
        sound(level, x, y, z, SoundEvents.AMETHYST_BLOCK_RESONATE, 0.8F, shrinking ? 1.5F : 0.8F);
        DelayedSounds.schedule(level, 5, x, y, z, SoundEvents.AMETHYST_BLOCK_RESONATE, 0.7F, 1.2F);
        DelayedSounds.schedule(level, 11, x, y, z, SoundEvents.AMETHYST_BLOCK_CHIME, 0.6F, shrinking ? 0.8F : 1.5F);
    }

    private static void sound(Level level, double x, double y, double z, SoundEvent event, float volume, float pitch) {
        level.playSound(null, x, y, z, event, SoundSource.PLAYERS, volume, pitch);
    }

    private static void message(Player user, String key, String amount) {
        user.displayClientMessage(amount == null ? Component.translatable(key) : Component.translatable(key, amount), true);
    }

    private ScaleService() {}
}
