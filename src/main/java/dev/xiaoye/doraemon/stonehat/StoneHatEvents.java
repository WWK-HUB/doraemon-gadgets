package dev.xiaoye.doraemon.stonehat;

import dev.xiaoye.doraemon.DoraemonGadgets;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

import java.util.HashSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Mod.EventBusSubscriber(modid = DoraemonGadgets.MOD_ID)
public final class StoneHatEvents {
    private static final Set<UUID> HIDDEN_LAST_TICK = new HashSet<>();
    private static final Map<UUID, Integer> PARTICLE_TICKS = new HashMap<>();
    private static final DustParticleOptions DUST = new DustParticleOptions(new Vector3f(.72F, .75F, .78F), .75F);

    @SubscribeEvent public static void changeTarget(LivingChangeTargetEvent event) {
        if (!event.getEntity().level().isClientSide && event.getEntity() instanceof Mob
                && event.getNewTarget() instanceof Player player && StoneHatState.isIgnored(player)) {
            event.setNewTarget(null);
        }
    }

    /** Only inspect a mob's current target, without a per-player area scan. */
    @SubscribeEvent public static void mobTick(LivingEvent.LivingTickEvent event) {
        if (!(event.getEntity() instanceof Mob mob) || mob.level().isClientSide) return;
        if (!(mob instanceof Creeper) && mob.tickCount % 5 != 0) return;
        if (mob.getTarget() instanceof Player player && StoneHatState.isIgnored(player)) {
            mob.setTarget(null);
            if (mob instanceof Creeper creeper) creeper.setSwellDir(-1);
        }
    }

    @SubscribeEvent public static void attack(LivingHurtEvent event) {
        if (event.getEntity().level().isClientSide || event.getAmount() <= 0) return;
        if (!(event.getSource().getEntity() instanceof Player player) || event.getEntity() == player
                || !StoneHatState.isActive(player)) return;
        boolean alreadyRevealed = StoneHatState.isRevealed(player);
        StoneHatState.reveal(player);
        if (!alreadyRevealed) player.displayClientMessage(Component.translatable("message.doraemon_gadgets.stone_hat.revealed"), true);
    }

    @SubscribeEvent public static void playerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.player.level().isClientSide) return;
        Player player = event.player;
        StoneHatState.updateArmor(player);
        boolean expired = StoneHatState.tick(player);
        if (expired && StoneHatState.isActive(player)) {
            player.displayClientMessage(Component.translatable("message.doraemon_gadgets.stone_hat.hidden"), true);
        }
        boolean hidden = StoneHatState.isIgnored(player);
        UUID id = player.getUUID();
        if (hidden && HIDDEN_LAST_TICK.add(id)) PARTICLE_TICKS.put(id, 8);
        else if (!hidden) { HIDDEN_LAST_TICK.remove(id); PARTICLE_TICKS.remove(id); }
        int left = PARTICLE_TICKS.getOrDefault(id, 0);
        if (left > 0) {
            particles(player);
            if (left == 1) PARTICLE_TICKS.remove(id);
            else PARTICLE_TICKS.put(id, left - 1);
        }
    }

    @SubscribeEvent public static void death(LivingDeathEvent event) {
        if (event.getEntity() instanceof Player player && !player.level().isClientSide) clear(player);
    }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!event.getEntity().level().isClientSide) clear(event.getEntity());
    }
    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent event) { clear(event.getEntity()); }
    @SubscribeEvent public static void respawn(PlayerEvent.PlayerRespawnEvent event) { clear(event.getEntity()); }
    @SubscribeEvent public static void dimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        // Preserve the attack-reveal timer so teleporting cannot bypass it.
        HIDDEN_LAST_TICK.remove(event.getEntity().getUUID());
        PARTICLE_TICKS.remove(event.getEntity().getUUID());
    }
    @SubscribeEvent public static void stopped(ServerStoppedEvent event) {
        HIDDEN_LAST_TICK.clear(); PARTICLE_TICKS.clear(); StoneHatState.clearAll();
    }
    private static void clear(Player player) {
        StoneHatState.clear(player);
        StoneHatState.updateArmor(player);
        HIDDEN_LAST_TICK.remove(player.getUUID());
        PARTICLE_TICKS.remove(player.getUUID());
    }
    private static void particles(Player player) {
        if (!(player.level() instanceof ServerLevel level)) return;
        double y = player.getY() + player.getBbHeight() * .8;
        level.sendParticles(DUST, player.getX(), y, player.getZ(), 2, .28, .24, .28, .015);
    }
    private StoneHatEvents() {}
}
