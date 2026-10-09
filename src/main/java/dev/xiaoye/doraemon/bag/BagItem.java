package dev.xiaoye.doraemon.bag;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import java.util.List;

/**
 * One item that can be worn on the chest, installed on a chestplate, or simply used
 * from the inventory. It grants no armour value and no attribute modifiers.
 */
public final class BagItem extends Item {
    public BagItem() { super(new Properties().stacksTo(1)); }

    @Override public EquipmentSlot getEquipmentSlot(ItemStack stack) { return EquipmentSlot.CHEST; }
    @Override public boolean canEquip(ItemStack stack, EquipmentSlot slot, Entity entity) { return slot == EquipmentSlot.CHEST; }

    /** Plain right-click opens the very same screen the inventory entry opens. */
    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (player instanceof ServerPlayer server) BagService.openHeld(server, held);
        return InteractionResultHolder.sidedSuccess(held, level.isClientSide);
    }

    /** Identity is assigned server-side only, so client copies never invent one. */
    @Override public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (!level.isClientSide) BagData.ensureId(stack);
    }

    @Override public void appendHoverText(ItemStack stack, Level level, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("tooltip.doraemon_gadgets.bag"));
        lines.add(Component.translatable("tooltip.doraemon_gadgets.bag_quickslot"));
    }
}
