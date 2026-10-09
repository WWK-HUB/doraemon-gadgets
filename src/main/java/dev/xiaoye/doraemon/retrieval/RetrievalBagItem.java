package dev.xiaoye.doraemon.retrieval;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;
import java.util.UUID;

public final class RetrievalBagItem extends Item {
    public RetrievalBagItem() { super(new Properties().stacksTo(1)); }

    public static UUID ensureId(ItemStack stack) {
        if (!stack.getOrCreateTag().hasUUID(RetrievalBagData.BAG_ID))
            stack.getOrCreateTag().putUUID(RetrievalBagData.BAG_ID, UUID.randomUUID());
        return stack.getOrCreateTag().getUUID(RetrievalBagData.BAG_ID);
    }
    public static UUID id(ItemStack stack) {
        return stack.isEmpty() || stack.getTag() == null || !stack.getTag().hasUUID(RetrievalBagData.BAG_ID)
                ? null : stack.getTag().getUUID(RetrievalBagData.BAG_ID);
    }
    @Override public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (!level.isClientSide) ensureId(stack);
    }
    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer server) RetrievalBagService.open(server, hand);
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }
    @Override public void appendHoverText(ItemStack stack, Level level, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("tooltip.doraemon_gadgets.retrieval_bag"));
        lines.add(Component.translatable("tooltip.doraemon_gadgets.retrieval_bag.use"));
    }
}
