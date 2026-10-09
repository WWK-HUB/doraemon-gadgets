package dev.xiaoye.doraemon.bag;

import net.minecraft.world.item.ItemStack;

/** What a bag may hold and what a quick-slot binding considers the same item. */
public final class BagRules {
    /** Nesting is forbidden: no bag, and no chestplate that carries a bag. */
    public static boolean canStore(ItemStack stack) {
        if (stack.isEmpty()) return true;
        return !BagData.isBag(stack) && !BagData.hasInstalledBag(stack);
    }

    public static boolean isBindable(ItemStack stack) {
        return !stack.isEmpty() && canStore(stack);
    }

    /**
     * A binding remembers one exact stack, so a configured gadget (for example a
     * penetration ring with its own depth) never matches a differently configured
     * one. Stacks without custom data therefore behave like a plain item-id match.
     */
    public static boolean matches(ItemStack binding, ItemStack candidate) {
        return !binding.isEmpty() && !candidate.isEmpty() && ItemStack.isSameItemSameTags(binding, candidate);
    }

    private BagRules() {}
}
