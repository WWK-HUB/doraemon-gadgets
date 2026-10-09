package dev.xiaoye.doraemon.enlarginglight;

import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.registry.GadgetRegistry;
import dev.xiaoye.doraemon.scale.ScaleService;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Right-clicking an entity is routed through this event so both lights also work on
 * targets that normally swallow the click (villagers open their trades that way). Shift always
 * means the user, no matter what the crosshair is pointing at.
 */
@Mod.EventBusSubscriber(modid = DoraemonGadgets.MOD_ID)
public final class EnlargingLightInteractions {
    @SubscribeEvent public static void entityInteract(PlayerInteractEvent.EntityInteract event) {
        handle(event);
    }

    @SubscribeEvent public static void entityInteractSpecific(PlayerInteractEvent.EntityInteractSpecific event) {
        handle(event);
    }

    private static void handle(PlayerInteractEvent event) {
        Player player = event.getEntity();
        if (event.getHand() != InteractionHand.MAIN_HAND ||
                (!event.getItemStack().is(GadgetRegistry.ENLARGING_LIGHT.get())
                        && !event.getItemStack().is(GadgetRegistry.SHRINKING_LIGHT.get()))) return;
        // The light owns this click: the vanilla entity interaction must not run as well.
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
        if (!player.level().isClientSide()) ScaleService.fire(player);
    }

    private EnlargingLightInteractions() {}
}
