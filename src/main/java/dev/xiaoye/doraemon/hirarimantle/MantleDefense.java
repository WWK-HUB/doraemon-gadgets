package dev.xiaoye.doraemon.hirarimantle;

import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.network.MantleNetwork;
import dev.xiaoye.doraemon.registry.GadgetRegistry;
import dev.xiaoye.doraemon.shockgun.ShockState;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEquipmentChangeEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.*;

@Mod.EventBusSubscriber(modid = DoraemonGadgets.MOD_ID)
public final class MantleDefense {
    public static final double FRONT_COSINE = .5; // 120 degree cone, measured against the current view vector.
    private static final String COOLDOWN_END = "doraemon_gadgets:mantle_cooldown_end";
    private static final Map<Player, Swing> SWINGS = new WeakHashMap<>();
    private static final class Swing {
        final ItemStack stack;
        final InteractionHand hand;
        final int slot;
        final ServerLevel level;
        final long end;
        int blocks;
        final Set<Object> attacks = new HashSet<>();
        Swing(Player player, InteractionHand hand) {
            this.stack = player.getItemInHand(hand); this.hand = hand; this.slot = player.getInventory().selected;
            this.level = (ServerLevel) player.level(); this.end = level.getGameTime() + HirariMantleItem.WINDOW;
        }
    }
    private static long clock(Player player) { return player.getServer().overworld().getGameTime(); }
    public static boolean start(Player player, InteractionHand hand) {
        if (!(player.level() instanceof ServerLevel level) || !player.isAlive() || player.isSpectator()
                || ShockState.isShocked(player) || !(player.getItemInHand(hand).getItem() instanceof HirariMantleItem)
                || player.getItemInHand(hand).getDamageValue() >= HirariMantleItem.DURABILITY
                || player.getCooldowns().isOnCooldown(GadgetRegistry.HIRARI_MANTLE.get())
                || player.getPersistentData().getLong(COOLDOWN_END) > clock(player)) return false;
        SWINGS.put(player, new Swing(player, hand));
        player.getPersistentData().putLong(COOLDOWN_END, clock(player) + HirariMantleItem.COOLDOWN);
        player.getCooldowns().addCooldown(GadgetRegistry.HIRARI_MANTLE.get(), HirariMantleItem.COOLDOWN);
        player.awardStat(Stats.ITEM_USED.get(GadgetRegistry.HIRARI_MANTLE.get()));
        MantleNetwork.animate(player, hand, true);
        level.playSound(null, player.blockPosition(), SoundEvents.WOOL_HIT, SoundSource.PLAYERS, .6F, 1.4F);
        return true;
    }
    private static Swing active(Player player) {
        Swing swing = SWINGS.get(player);
        if (swing == null) return null;
        if (!player.isAlive() || player.isSpectator() || ShockState.isShocked(player) || swing.level != player.level()
                || swing.end <= player.level().getGameTime() || swing.stack.isEmpty()
                || swing.stack.getDamageValue() >= swing.stack.getMaxDamage()
                || player.getItemInHand(swing.hand) != swing.stack
                || swing.hand == InteractionHand.MAIN_HAND && swing.slot != player.getInventory().selected) {
            stop(player); return null;
        }
        return swing;
    }
    public static void stop(Player player) {
        if (!(player.level() instanceof ServerLevel)) return;
        Swing removed = SWINGS.remove(player);
        if (removed != null) MantleNetwork.animate(player, removed.hand, false);
    }
    /** Called after an inventory packet too, so switching away and back within one tick cannot revive a parry. */
    public static void equipmentChanged(Player player) { active(player); }

    public static boolean frontal(Player player, Vec3 origin) {
        Vec3 toward = origin.subtract(player.getBoundingBox().getCenter());
        return toward.lengthSqr() > 1.0E-8 && player.getLookAngle().dot(toward.normalize()) >= FRONT_COSINE;
    }
    private static boolean incoming(Player player, Projectile shot) {
        Vec3 motion = shot.getDeltaMovement();
        Vec3 toward = player.getBoundingBox().getCenter().subtract(shot.position());
        return Double.isFinite(motion.lengthSqr()) && motion.lengthSqr() > 1.0E-8 && frontal(player, shot.position())
                && motion.normalize().dot(toward.normalize()) > .1;
    }
    private static boolean pvpAllowed(Entity source, Entity target) {
        return !(source instanceof Player from && target instanceof Player to && from != to)
                || from.getServer() != null && from.getServer().isPvpAllowed() && from.canHarmPlayer(to);
    }
    private static boolean permitted(Player player, Entity target) {
        return pvpAllowed(player, target) && (target == null
                || !MinecraftForge.EVENT_BUS.post(new AttackEntityEvent(player, target)));
    }
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void projectile(ProjectileImpactEvent event) {
        Projectile shot = event.getProjectile();
        if (shot.level().isClientSide || event.getImpactResult() != ProjectileImpactEvent.ImpactResult.DEFAULT
                || !(event.getRayTraceResult() instanceof EntityHitResult hit)) return;
        // Reflections keep participating in server/third-party combat protection on every later impact.
        var data = shot.getPersistentData().getCompound(MantleReflection.DATA);
        if (data.hasUUID("Reflector") && shot.level() instanceof ServerLevel level) {
            Entity reflector = level.getEntity(data.getUUID("Reflector"));
            Entity cachedOwner = shot.getOwner();
            if (reflector == null && cachedOwner instanceof Player && !cachedOwner.isRemoved()
                    && cachedOwner.getUUID().equals(data.getUUID("Reflector"))) reflector = cachedOwner;
            Entity original = data.hasUUID("OriginalOwner") ? level.getEntity(data.getUUID("OriginalOwner")) : null;
            if (original == null && data.hasUUID("OriginalOwner") && hit.getEntity().getUUID().equals(data.getUUID("OriginalOwner")))
                original = hit.getEntity();
            // A disconnected owner cannot turn a player-owned shot into anonymous PvP damage.
            if (hit.getEntity() instanceof Player && (!(reflector instanceof Player)
                        || data.getBoolean("OriginalPlayer") && !(original instanceof Player))
                    || !pvpAllowed(reflector, hit.getEntity()) || !pvpAllowed(original, hit.getEntity())
                    || reflector instanceof Player player && !permitted(player, hit.getEntity())) {
                event.setCanceled(true); return;
            }
        }
        if (!(hit.getEntity() instanceof Player player)) return;
        if (MantleReflection.protectedFrom(shot, player)) { event.setCanceled(true); return; }
        Swing swing = active(player);
        if (swing == null || MantleReflection.recentlyReflected(shot) || !incoming(player, shot)
                || shot.getType().is(MantleReflection.DENY) || !pvpAllowed(shot.getOwner(), player)) return;
        String key = "projectile:" + shot.getUUID() + ":" + player.level().getGameTime();
        if (swing.attacks.contains(key)) { event.setCanceled(true); return; }
        if (swing.blocks >= HirariMantleItem.MAX_BLOCKS) return;
        var compat = new ReflectCompatEvent(shot, player, MantleReflection.standard(shot) ? MantleReflection::reflect : null);
        if (MinecraftForge.EVENT_BUS.post(compat) || compat.getAdapter() == null || !permitted(player, shot.getOwner())) return;
        Entity owner = shot.getOwner();
        Vec3 contact = player.getBoundingBox().inflate(.3).clip(shot.position(), shot.position().add(shot.getDeltaMovement()))
                .orElse(player.getBoundingBox().getCenter().add(player.getLookAngle().scale(.35)));
        if (!compat.getAdapter().reflect(shot, player, MantleReflection.returningVelocity(shot, player))) return;
        MantleReflection.mark(shot, player, owner);
        event.setCanceled(true);
        success(player, swing, key, contact);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void melee(LivingAttackEvent event) {
        if (!(event.getEntity() instanceof Player player) || player.level().isClientSide || event.getAmount() <= 0) return;
        Swing swing = active(player);
        DamageSource damage = event.getSource();
        if (swing == null || !(damage.getDirectEntity() instanceof LivingEntity attacker)
                || damage.getEntity() != attacker || attacker == player || !attacker.isAlive()
                || damage.is(DamageTypeTags.IS_PROJECTILE) || damage.is(DamageTypeTags.IS_EXPLOSION)
                || damage.is(DamageTypeTags.IS_FIRE) || damage.is(DamageTypeTags.BYPASSES_ARMOR)
                || !(damage.is(net.minecraft.world.damagesource.DamageTypes.MOB_ATTACK)
                    || damage.is(net.minecraft.world.damagesource.DamageTypes.MOB_ATTACK_NO_AGGRO)
                    || damage.is(net.minecraft.world.damagesource.DamageTypes.PLAYER_ATTACK))
                || !frontal(player, attacker.getBoundingBox().getCenter()) || !pvpAllowed(attacker, player)) return;
        // Distinct attacks by the same attacker in one tick still consume separate charges.
        // Only a replay of this exact attack event is a duplicate.
        LivingAttackEvent key = event;
        if (swing.attacks.contains(key)) { event.setCanceled(true); return; }
        if (swing.blocks >= HirariMantleItem.MAX_BLOCKS) return;
        if (!permitted(player, attacker)) return;
        event.setCanceled(true);
        // Ordinary knockback observes resistance and Forge protection. Riding relationships remain intact.
        if (!attacker.isPassenger() && !attacker.isVehicle() && !attacker.getType().is(MantleReflection.NO_SIDE_PUSH)) {
            Vec3 forward = player.getLookAngle();
            Vec3 side = new Vec3(-forward.z, 0, forward.x).normalize();
            if (attacker.position().subtract(player.position()).dot(side) < 0) side = side.scale(-1);
            attacker.knockback(.35, -side.x, -side.z);
            attacker.hurtMarked = true;
        }
        success(player, swing, key, player.getBoundingBox().getCenter().add(player.getLookAngle().scale(.45)));
    }
    private static void success(Player player, Swing swing, Object key, Vec3 point) {
        swing.attacks.add(key); swing.blocks++;
        // This item's fixed cost is deliberately independent of the suit's discounted gadget use.
        swing.stack.hurtAndBreak(1, player, p -> p.broadcastBreakEvent(swing.hand));
        swing.level.sendParticles(ParticleTypes.CRIT, point.x, point.y, point.z, 5, .12, .12, .12, .04);
        swing.level.playSound(null, point.x, point.y, point.z, SoundEvents.WOOL_HIT, SoundSource.PLAYERS, .65F, 1.8F);
        swing.level.playSound(null, point.x, point.y, point.z, SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, .25F, 1.6F);
        if (swing.stack.isEmpty()) stop(player);
    }
    @SubscribeEvent public static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && !event.player.level().isClientSide) active(event.player);
    }
    @SubscribeEvent public static void equipment(LivingEquipmentChangeEvent event) {
        if (event.getEntity() instanceof Player player && !player.level().isClientSide) equipmentChanged(player);
    }
    @SubscribeEvent public static void death(LivingDeathEvent event) { if (event.getEntity() instanceof Player player) stop(player); }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event) { stop(event.getEntity()); }
    @SubscribeEvent public static void dimension(PlayerEvent.PlayerChangedDimensionEvent event) { stop(event.getEntity()); }
    @SubscribeEvent public static void clone(PlayerEvent.Clone event) {
        stop(event.getOriginal());
        event.getEntity().getPersistentData().putLong(COOLDOWN_END, event.getOriginal().getPersistentData().getLong(COOLDOWN_END));
    }
    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        Player player = event.getEntity(); stop(player);
        int left = (int)Math.min(HirariMantleItem.COOLDOWN, Math.max(0, player.getPersistentData().getLong(COOLDOWN_END) - clock(player)));
        if (left > 0) player.getCooldowns().addCooldown(GadgetRegistry.HIRARI_MANTLE.get(), left);
    }
    private MantleDefense() {}
}
