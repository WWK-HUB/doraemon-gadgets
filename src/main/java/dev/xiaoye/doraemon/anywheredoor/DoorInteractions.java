package dev.xiaoye.doraemon.anywheredoor;

import dev.xiaoye.doraemon.DoraemonGadgets;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = DoraemonGadgets.MOD_ID)
public final class DoorInteractions {
    @SubscribeEvent public static void rightClick(PlayerInteractEvent.RightClickBlock e) {
        // Vanilla sneaking with a held item skips Block.use; the door always owns this gesture.
        if (e.getUseBlock() != Event.Result.DENY && e.getLevel().getBlockState(e.getPos()).getBlock() instanceof AnywhereDoorBlock) {
            e.setUseBlock(Event.Result.ALLOW); e.setUseItem(Event.Result.DENY);
        }
    }
    private DoorInteractions() {}
}
