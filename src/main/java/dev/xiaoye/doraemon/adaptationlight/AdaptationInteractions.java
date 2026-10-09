package dev.xiaoye.doraemon.adaptationlight;

import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.registry.GadgetRegistry;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 右键单位的点击走这条事件，这样适应灯也能照到平时会吃掉点击的目标（村民会顺手打开交易）。
 * Shift 永远表示照自己，和准星上有没有别的单位无关。
 */
@Mod.EventBusSubscriber(modid = DoraemonGadgets.MOD_ID)
public final class AdaptationInteractions {
    @SubscribeEvent public static void entityInteract(PlayerInteractEvent.EntityInteract event) {
        handle(event);
    }

    @SubscribeEvent public static void entityInteractSpecific(PlayerInteractEvent.EntityInteractSpecific event) {
        handle(event);
    }

    private static void handle(PlayerInteractEvent event) {
        Player player = event.getEntity();
        if (event.getHand() != InteractionHand.MAIN_HAND
                || !event.getItemStack().is(GadgetRegistry.ADAPTATION_LIGHT.get())) return;
        // 这次点击归适应灯，原版实体交互不再执行。
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
        if (!player.level().isClientSide()) AdaptationService.fire(player);
    }

    private AdaptationInteractions() {}
}
