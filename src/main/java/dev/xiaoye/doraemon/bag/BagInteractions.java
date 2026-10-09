package dev.xiaoye.doraemon.bag;

import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.takecopter.TakeCopterBlock;
import dev.xiaoye.doraemon.takecopter.TakeCopterData;
import dev.xiaoye.doraemon.stonehat.StoneHatState;
import net.minecraft.nbt.CompoundTag;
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

/**
 * Shift + right-click on an armour stand installs a held bag on the chestplate it
 * wears, and an empty hand takes it back. Both paths are intercepted before vanilla
 * swaps equipment, and the chestplate itself is never replaced or rebuilt.
 */
@Mod.EventBusSubscriber(modid = DoraemonGadgets.MOD_ID)
public final class BagInteractions {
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
        ItemStack chest = stand.getItemBySlot(EquipmentSlot.CHEST);
        boolean installing = BagData.isBag(held);
        // Head attachments take precedence over the chestplate's bag for an empty-hand gesture.
        boolean removing = held.isEmpty() && BagData.hasInstalledBag(chest)
                && !TakeCopterData.isInstalled(stand.getItemBySlot(EquipmentSlot.HEAD))
                && !StoneHatState.isInstalled(stand.getItemBySlot(EquipmentSlot.HEAD));
        if (!installing && !removing) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(player.level().isClientSide));
        if (event.getHand() != InteractionHand.MAIN_HAND || player.level().isClientSide) return;
        if (!player.mayBuild() || !stand.isAlive() || stand.isMarker() || stand.isInvisible()
                || !player.level().mayInteract(player, stand.blockPosition())) return;
        // Respect vanilla mapmakers' disabled/take/place equipment locks.
        int disabled = stand.saveWithoutId(new CompoundTag()).getInt("DisabledSlots");
        int index = EquipmentSlot.CHEST.getFilterFlag();
        if ((disabled & ((1 << index) | (1 << (index + 8)) | (1 << (index + 16)))) != 0) return;
        if (installing) {
            if (!BagData.isChestplate(chest)) {
                BagService.tell(player, "need_chestplate");
            } else if (!BagData.install(chest, held)) {
                BagService.tell(player, "already_installed");
            } else {
                stand.setItemSlot(EquipmentSlot.CHEST, chest);
                player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                BagService.tell(player, "installed");
            }
        } else {
            ItemStack recovered = BagData.uninstall(chest);
            stand.setItemSlot(EquipmentSlot.CHEST, chest);
            TakeCopterBlock.giveOrDrop(player, recovered);
            BagService.tell(player, "removed");
        }
        player.getInventory().setChanged();
    }

    private BagInteractions() {}
}
