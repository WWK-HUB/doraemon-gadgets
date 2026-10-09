package dev.xiaoye.doraemon.encyclopedia;

import dev.xiaoye.doraemon.DoraemonGadgets;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/** The framework owns navigation, resource loading and the player's reading history. */
public final class EncyclopediaItem extends Item {
    public static final ResourceLocation BOOK = ResourceLocation.fromNamespaceAndPath(
            DoraemonGadgets.MOD_ID, "future_technology_encyclopedia");

    public EncyclopediaItem() {
        super(new Properties().stacksTo(1));
    }

    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer server) {
            if (dev.xiaoye.doraemon.compat.CompatManager.canOpenEncyclopedia())
                dev.xiaoye.doraemon.compat.adapter.PatchouliAdapter.open(server);
            else server.displayClientMessage(Component.translatable("message.doraemon_gadgets.encyclopedia.optional_dependency"), true);
        }
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
    }

    @Override public void appendHoverText(ItemStack stack, Level level, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("tooltip.doraemon_gadgets.encyclopedia"));
    }
}
