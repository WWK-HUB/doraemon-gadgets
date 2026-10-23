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

/** Enlarging light: one short pulse per right click, one size step per pulse, 8x at most. */
public final class EnlargingLightItem extends Item {
    public EnlargingLightItem() { super(new Item.Properties().durability(dev.xiaoye.doraemon.equipment.GadgetDurability.LIGHT_DURABILITY)); }

    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (hand != InteractionHand.MAIN_HAND || !player.isAlive() || player.isSpectator()
                || player.getCooldowns().isOnCooldown(this))
            return InteractionResultHolder.fail(stack);
        // Clients only predict the swing; the server re-checks item, target, size and space before growing.
        ScaleService.fire(player);
        return InteractionResultHolder.consume(stack);
    }

    @Override public void appendHoverText(ItemStack stack, Level level, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("tooltip.doraemon_gadgets.enlarging_light"));
    }
}
