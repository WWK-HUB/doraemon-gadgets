package dev.xiaoye.doraemon.hirarimantle;

import dev.xiaoye.doraemon.shockgun.ShockState;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import java.util.List;
import org.jetbrains.annotations.Nullable;

/** A single tap opens a short server-owned parry, never a held shield use. */
public final class HirariMantleItem extends Item {
    public static final int DURABILITY = 384, WINDOW = 8, COOLDOWN = 20, MAX_BLOCKS = 2;
    public HirariMantleItem() { super(new Properties().stacksTo(1).durability(DURABILITY)); }

    @Override public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged || oldStack.getItem() != newStack.getItem();
    }

    @Override public void initializeClient(java.util.function.Consumer<net.minecraftforge.client.extensions.common.IClientItemExtensions> consumer) {
        consumer.accept(new net.minecraftforge.client.extensions.common.IClientItemExtensions() {
            @Override public boolean applyForgeHandTransform(com.mojang.blaze3d.vertex.PoseStack pose,
                    net.minecraft.client.player.LocalPlayer player, net.minecraft.world.entity.HumanoidArm arm,
                    ItemStack stack, float partialTick, float equipProgress, float swingProgress) {
                return dev.xiaoye.doraemon.client.hirarimantle.MantleItemRenderer.handTransform(pose, player, arm, stack, partialTick, equipProgress);
            }
            @Override public net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return dev.xiaoye.doraemon.client.hirarimantle.MantleItemRenderer.instance();
            }
        });
    }

    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!player.isAlive() || player.isSpectator() || ShockState.isShocked(player)
                || stack.getDamageValue() >= stack.getMaxDamage() || player.getCooldowns().isOnCooldown(this))
            return InteractionResultHolder.fail(stack);
        if (level.isClientSide) dev.xiaoye.doraemon.client.hirarimantle.MantleClient.predict(player,hand);
        if (!level.isClientSide && !MantleDefense.start(player, hand)) return InteractionResultHolder.fail(stack);
        return InteractionResultHolder.consume(stack);
    }

    @Override public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("tooltip.doraemon_gadgets.hirari_mantle").withStyle(ChatFormatting.GRAY));
    }
}
