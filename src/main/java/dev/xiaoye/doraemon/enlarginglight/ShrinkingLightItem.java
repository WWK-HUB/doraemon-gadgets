package dev.xiaoye.doraemon.enlarginglight;

import dev.xiaoye.doraemon.scale.ScaleService;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import java.util.List;

/** One click reduces the original-size multiplier by one stored step, down to 1/8x. */
public final class ShrinkingLightItem extends Item {
    public ShrinkingLightItem() { super(new Item.Properties().durability(dev.xiaoye.doraemon.equipment.GadgetDurability.LIGHT_DURABILITY)); }

    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (hand != InteractionHand.MAIN_HAND || !player.isAlive() || player.isSpectator()
                || player.getCooldowns().isOnCooldown(this))
            return InteractionResultHolder.fail(stack);
        ScaleService.fire(player);
        return InteractionResultHolder.consume(stack);
    }

    @Override public void appendHoverText(ItemStack stack, Level level, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("tooltip.doraemon_gadgets.shrinking_light"));
    }
}
