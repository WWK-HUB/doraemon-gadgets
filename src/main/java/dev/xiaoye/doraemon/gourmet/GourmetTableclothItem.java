package dev.xiaoye.doraemon.gourmet;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import java.util.List;
import org.jetbrains.annotations.Nullable;

/** The exhausted cloth is still a container: ordinary break/repair mechanics must not consume it. */
public final class GourmetTableclothItem extends Item {
    public static final int CAPACITY = 256;
    private static final String USED = "doraemon_gadgets:gourmet_used";
    public static final String RECOVERY = "doraemon_gadgets:gourmet_recovery";
    public GourmetTableclothItem() { super(new Properties().stacksTo(1).durability(CAPACITY).fireResistant()); }
    public static int used(ItemStack stack) { return stack.hasTag() ? Mth.clamp(stack.getTag().getInt(USED), 0, CAPACITY) : 0; }
    public static int remaining(ItemStack stack) { return CAPACITY - used(stack); }
    public static void spend(ItemStack stack, int points) {
        if (points < 0 || points > remaining(stack)) throw new IllegalArgumentException("Invalid cloth expenditure");
        stack.getOrCreateTag().putInt(USED, used(stack) + points);
    }
    @Override public int getDamage(ItemStack stack) { return used(stack); }
    @Override public void setDamage(ItemStack stack, int value) {
        // Native repairs cannot refill this finite budget. The original full ItemStack is always retained.
        if (value > used(stack)) stack.getOrCreateTag().putInt(USED, Math.min(CAPACITY, value));
    }
    @Override public boolean isDamageable(ItemStack stack) { return false; }
    @Override public boolean isDamaged(ItemStack stack) { return false; }
    @Override public boolean isRepairable(ItemStack stack) { return false; }
    @Override public boolean isEnchantable(ItemStack stack) { return false; }
    @Override public boolean isBookEnchantable(ItemStack stack, ItemStack book) { return false; }
    @Override public boolean isValidRepairItem(ItemStack stack, ItemStack ingredient) { return false; }
    @Override public boolean isBarVisible(ItemStack stack) { return used(stack) > 0; }
    @Override public int getBarWidth(ItemStack stack) { return Math.round(13F * remaining(stack) / CAPACITY); }
    @Override public int getBarColor(ItemStack stack) { return Mth.hsvToRgb(remaining(stack) / (float) CAPACITY / 3F, 1, 1); }
    @Override public InteractionResult useOn(UseOnContext context) { return GourmetTableclothEntity.place(context); }
    @Override public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> text, TooltipFlag flags) {
        text.add(Component.translatable("gourmet.remaining", remaining(stack), CAPACITY).withStyle(ChatFormatting.AQUA));
        text.add(Component.translatable("gourmet.tooltip").withStyle(ChatFormatting.GRAY));
        if (stack.hasTag() && stack.getTag().contains(RECOVERY))
            text.add(Component.translatable("gourmet.recovered").withStyle(ChatFormatting.GOLD));
    }
}
