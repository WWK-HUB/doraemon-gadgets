package dev.xiaoye.doraemon.adaptationlight;

import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import java.util.List;

/** 适应灯：普通右键照射准星命中的单位，Shift + 右键照射自己。 */
public final class AdaptationLightItem extends Item {
    public AdaptationLightItem() { super(new Item.Properties().durability(dev.xiaoye.doraemon.equipment.GadgetDurability.LIGHT_DURABILITY)); }

    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (hand != InteractionHand.MAIN_HAND || !player.isAlive() || player.isSpectator()
                || player.getCooldowns().isOnCooldown(this))
            return InteractionResultHolder.fail(stack);
        // 客户端只负责挥动；是否命中、目标能否适应都由服务端重新判定。
        AdaptationService.fire(player);
        return InteractionResultHolder.consume(stack);
    }

    @Override public void appendHoverText(ItemStack stack, Level level, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("tooltip.doraemon_gadgets.adaptation_light"));
    }
}
