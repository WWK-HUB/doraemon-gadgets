package dev.xiaoye.doraemon.timecloth;

import dev.xiaoye.doraemon.DoraemonGadgets;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Run before sitting, feeding, mounting and villager trading consume the same right click. */
@Mod.EventBusSubscriber(modid = DoraemonGadgets.MOD_ID)
public final class TimeClothEvents {
    @SubscribeEvent
    public static void logout(net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) {
        // PlayerList fires this before saving inventory; a transient input slot is not part of that save.
        if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player && player.containerMenu instanceof TimeClothMenu)
            player.doCloseContainer();
    }
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void block(PlayerInteractEvent.RightClickBlock event) {
        // Let the item report unsupported targets instead of opening containers or toggling doors.
        // Keep useItem unchanged so an earlier protection veto still takes precedence.
        if (event.getItemStack().getItem() instanceof TimeClothItem)
            event.setUseBlock(net.minecraftforge.eventbus.api.Event.Result.DENY);
    }
    @SubscribeEvent
    public static void breedingWait(net.minecraftforge.event.entity.living.LivingEvent.LivingTickEvent event) {
        if (event.getEntity() instanceof net.minecraft.world.entity.animal.Animal animal && !animal.level().isClientSide) {
            var data = animal.getPersistentData();
            int remaining = data.getInt(TimeClothChanges.BREEDING);
            if (remaining > 0) data.putInt(TimeClothChanges.BREEDING, remaining - 1);
        }
    }
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void interact(PlayerInteractEvent.EntityInteract event) {
        if (event.getItemStack().getItem() instanceof TimeClothItem item && event.getTarget() instanceof LivingEntity living) {
            var result = item.interactLivingEntity(event.getItemStack(), event.getEntity(), living, event.getHand());
            event.setCancellationResult(event.getLevel().isClientSide ? net.minecraft.world.InteractionResult.SUCCESS : result);
            event.setCanceled(true);
        }
    }
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void specific(PlayerInteractEvent.EntityInteractSpecific event) {
        if (event.getItemStack().getItem() instanceof TimeClothItem item && event.getTarget() instanceof LivingEntity living) {
            var result = item.interactLivingEntity(event.getItemStack(), event.getEntity(), living, event.getHand());
            event.setCancellationResult(event.getLevel().isClientSide ? net.minecraft.world.InteractionResult.SUCCESS : result);
            event.setCanceled(true);
        }
    }
    private TimeClothEvents() {}
}
