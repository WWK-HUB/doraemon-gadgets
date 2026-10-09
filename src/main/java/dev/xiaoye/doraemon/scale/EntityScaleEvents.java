package dev.xiaoye.doraemon.scale;

import dev.xiaoye.doraemon.DoraemonGadgets;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.EntityEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Server side wiring of the entity scale system. */
@Mod.EventBusSubscriber(modid = DoraemonGadgets.MOD_ID)
public final class EntityScaleEvents {
    /**
     * The one physical hook: whatever size vanilla computed for this pose is multiplied by the
     * current scale, which moves the hitbox, eye height and picking box together with the model.
     */
    @SubscribeEvent public static void size(EntityEvent.Size event) {
        if (event.getEntity().level().isClientSide() || !(event.getEntity() instanceof LivingEntity entity)) return;
        float scale = ScaleService.scaleOf(entity);
        if (scale == 1.0F) return;
        event.setNewSize(EntityDimensions.scalable(event.getNewSize().width * scale, event.getNewSize().height * scale));
        event.setNewEyeHeight(event.getNewEyeHeight() * scale);
    }

    @SubscribeEvent public static void tick(LivingEvent.LivingTickEvent event) {
        ScaleService.tickAnimation(event.getEntity());
    }

    /** Entities coming back from disk regain their stored size and their size-linked attributes. */
    @SubscribeEvent public static void join(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof LivingEntity entity)) return;
        if (EntityScale.level(entity) != EntityScale.MIN_LEVEL) entity.refreshDimensions();
        // Unconditional: a 1x entity also needs any stale size modifier removed.
        ScaleAttributes.apply(entity);
    }

    /** Jump velocity is rebuilt from the target jump height, so it must match the server's scale. */
    @SubscribeEvent public static void jump(LivingEvent.LivingJumpEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide()) return;
        ScaleAttributes.adjustJump(entity, ScaleAttributes.scale(entity));
    }

    @SubscribeEvent public static void tracking(PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof ServerPlayer viewer && event.getTarget() instanceof LivingEntity subject)
            ScaleService.sync(viewer, subject);
    }

    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent event) { syncSelf(event.getEntity()); }
    @SubscribeEvent public static void respawn(PlayerEvent.PlayerRespawnEvent event) { syncSelf(event.getEntity()); }
    @SubscribeEvent public static void dimension(PlayerEvent.PlayerChangedDimensionEvent event) { syncSelf(event.getEntity()); }

    /** Size belongs to the player, so it is carried over to the respawned body. */
    @SubscribeEvent public static void clone(PlayerEvent.Clone event) {
        EntityScale.setLevel(event.getEntity(), EntityScale.level(event.getOriginal()));
        ScaleAttributes.apply(event.getEntity());
    }

    private static void syncSelf(Player player) {
        if (!(player instanceof ServerPlayer server)) return;
        server.refreshDimensions();
        ScaleAttributes.apply(server);
        ScaleService.sync(server, server);
    }

    private EntityScaleEvents() {}
}
