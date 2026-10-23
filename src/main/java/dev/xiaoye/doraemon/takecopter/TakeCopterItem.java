package dev.xiaoye.doraemon.takecopter;

import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import java.util.List;

/** One item: place it, wear it or store this exact stack on a helmet. No armor stats. */
public final class TakeCopterItem extends BlockItem {
    public TakeCopterItem(Block block) { super(block, new Properties().durability(dev.xiaoye.doraemon.equipment.GadgetDurability.COPTER_DURABILITY)); }

    @Override public EquipmentSlot getEquipmentSlot(ItemStack stack) { return EquipmentSlot.HEAD; }
    @Override public boolean canEquip(ItemStack stack, EquipmentSlot slot, Entity entity) { return slot == EquipmentSlot.HEAD; }

    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (!player.getItemBySlot(EquipmentSlot.HEAD).isEmpty()) return InteractionResultHolder.fail(held);
        if (!level.isClientSide) {
            player.setItemSlot(EquipmentSlot.HEAD, held.split(1));
        }
        return InteractionResultHolder.sidedSuccess(held, level.isClientSide);
    }

    @Override public void appendHoverText(ItemStack stack, Level level, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("tooltip.doraemon_gadgets.take_copter"));
        lines.add(Component.translatable("tooltip.doraemon_gadgets.install"));
    }
}
