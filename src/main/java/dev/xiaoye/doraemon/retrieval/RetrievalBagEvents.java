package dev.xiaoye.doraemon.retrieval;

import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.registry.GadgetRegistry;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraft.server.level.ServerPlayer;

@Mod.EventBusSubscriber(modid = DoraemonGadgets.MOD_ID)
public final class RetrievalBagEvents {
    @SubscribeEvent public static void block(PlayerInteractEvent.RightClickBlock event) {
        if (!event.getItemStack().is(GadgetRegistry.RETRIEVAL_BAG.get())) return;
        event.setCanceled(true); event.setCancellationResult(InteractionResult.SUCCESS);
        if (event.getEntity() instanceof ServerPlayer player)
            RetrievalBagService.targetBlock(player, event.getHand(), event.getPos(), event.getFace());
    }
    @SubscribeEvent public static void entity(PlayerInteractEvent.EntityInteract event) {
        if (!event.getEntity().isShiftKeyDown() || !event.getItemStack().is(GadgetRegistry.RETRIEVAL_BAG.get())
                || !(event.getTarget() instanceof LivingEntity living)) return;
        event.setCanceled(true); event.setCancellationResult(InteractionResult.SUCCESS);
        if (event.getEntity() instanceof ServerPlayer player)
            RetrievalBagService.targetEntity(player, event.getHand(), living);
    }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        RetrievalBagService.logout(event.getEntity().getUUID());
    }
    @SubscribeEvent public static void hint(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.player instanceof ServerPlayer player && player.tickCount % 40 == 0)
            RetrievalBagService.hint(player);
    }
    @SubscribeEvent public static void stop(ServerStoppedEvent event) { RetrievalBagService.stop(); }
    private RetrievalBagEvents() {}
}
