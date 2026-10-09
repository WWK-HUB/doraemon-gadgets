package dev.xiaoye.doraemon.stonehat;

import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.registry.GadgetRegistry;
import dev.xiaoye.doraemon.takecopter.TakeCopterBlock;
import dev.xiaoye.doraemon.takecopter.TakeCopterData;
import net.minecraft.nbt.CompoundTag;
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
public final class StoneHatInteractions {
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
        boolean installing = held.is(GadgetRegistry.STONE_HAT.get());
        boolean removing = held.isEmpty() && StoneHatState.isInstalled(helmet) && !TakeCopterData.isInstalled(helmet);
        if (!installing && !removing) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(player.level().isClientSide));
        if (event.getHand() != InteractionHand.MAIN_HAND || player.level().isClientSide) return;
        if (!player.mayBuild() || !stand.isAlive() || stand.isMarker() || stand.isInvisible()
                || !player.level().mayInteract(player, stand.blockPosition())) return;
        int disabled = stand.saveWithoutId(new CompoundTag()).getInt("DisabledSlots");
        int index = EquipmentSlot.HEAD.getFilterFlag();
        if ((disabled & ((1 << index) | (1 << (index + 8)) | (1 << (index + 16)))) != 0) return;
        if (installing) {
            if (!TakeCopterData.isHelmet(helmet)) {
                tell(player, "need_helmet");
            } else if (!StoneHatState.install(helmet, held)) {
                tell(player, "already_installed");
            } else {
                stand.setItemSlot(EquipmentSlot.HEAD, helmet);
                tell(player, "installed");
            }
        } else {
            ItemStack recovered = StoneHatState.uninstall(helmet);
            stand.setItemSlot(EquipmentSlot.HEAD, helmet);
            TakeCopterBlock.giveOrDrop(player, recovered);
            tell(player, "removed");
        }
        player.getInventory().setChanged();
    }

    private static void tell(Player player, String key) {
        player.displayClientMessage(Component.translatable("message.doraemon_gadgets.stone_hat." + key), true);
    }
    private StoneHatInteractions() {}
}
