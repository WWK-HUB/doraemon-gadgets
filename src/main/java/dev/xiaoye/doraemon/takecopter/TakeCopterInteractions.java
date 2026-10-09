package dev.xiaoye.doraemon.takecopter;

import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.registry.GadgetRegistry;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = DoraemonGadgets.MOD_ID)
public final class TakeCopterInteractions {
    // Both paths must be intercepted: vanilla sends InteractAt first, then Interact
    // if it returned PASS. Successful/invalid copter gestures never fall through.
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void interactAt(PlayerInteractEvent.EntityInteractSpecific event) { handle(event); }
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void interact(PlayerInteractEvent.EntityInteract event) { handle(event); }

    private static void handle(PlayerInteractEvent event) {
        var target = event instanceof PlayerInteractEvent.EntityInteractSpecific specific ? specific.getTarget()
                : ((PlayerInteractEvent.EntityInteract) event).getTarget();
        Player player = event.getEntity();
        if (!(target instanceof ArmorStand stand) || !player.isShiftKeyDown()) return;
        ItemStack held = player.getMainHandItem();
        ItemStack helmet = stand.getItemBySlot(EquipmentSlot.HEAD);
        boolean installing = held.is(GadgetRegistry.TAKE_COPTER.get());
        boolean removing = held.isEmpty() && TakeCopterData.isInstalled(helmet);
        if (!installing && !removing) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(player.level().isClientSide));
        if (event.getHand() != InteractionHand.MAIN_HAND || player.level().isClientSide) return;
        if (!player.mayBuild() || !stand.isAlive() || stand.isMarker() || stand.isInvisible()
                || !player.level().mayInteract(player, stand.blockPosition())) return;
        // Respect vanilla mapmakers' disabled/take/place equipment locks.
        int disabled = stand.saveWithoutId(new net.minecraft.nbt.CompoundTag()).getInt("DisabledSlots");
        int index = EquipmentSlot.HEAD.getFilterFlag();
        if ((disabled & ((1 << index) | (1 << (index + 8)) | (1 << (index + 16)))) != 0) return;
        if (installing) {
            if (!TakeCopterData.isHelmet(helmet)) {
                player.displayClientMessage(Component.translatable("message.doraemon_gadgets.need_helmet"), true);
            } else if (!TakeCopterData.install(helmet, held)) {
                player.displayClientMessage(Component.translatable("message.doraemon_gadgets.already_installed"), true);
            } else {
                stand.setItemSlot(EquipmentSlot.HEAD, helmet);
                player.displayClientMessage(Component.translatable("message.doraemon_gadgets.installed"), true);
            }
        } else {
            ItemStack recovered = TakeCopterData.uninstall(helmet);
            stand.setItemSlot(EquipmentSlot.HEAD, helmet);
            TakeCopterBlock.giveOrDrop(player, recovered);
            player.displayClientMessage(Component.translatable("message.doraemon_gadgets.removed"), true);
        }
        player.getInventory().setChanged();
    }
    private TakeCopterInteractions() {}
}
