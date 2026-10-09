package dev.xiaoye.doraemon.bag;

import net.minecraft.world.item.ItemStack;
import java.util.ArrayList;
import java.util.List;

/**
 * Pure list arithmetic over a bag's slot list. Every move is a real stack move:
 * {@link #insert} builds the complete plan first and applies nothing unless the
 * whole stack fits, so a refused operation can never leave a partial copy behind.
 */
public final class BagContents {
    /** First slot whose stack matches the binding template, or -1. */
    public static int findMatch(List<ItemStack> items, ItemStack template) {
        for (int i = 0; i < items.size(); i++) {
            if (BagRules.matches(template, items.get(i))) return i;
        }
        return -1;
    }

    private static List<int[]> plan(List<ItemStack> items, ItemStack stack) {
        int remaining = stack.getCount();
        List<int[]> steps = new ArrayList<>();
        for (int i = 0; i < items.size() && remaining > 0; i++) {
            ItemStack slot = items.get(i);
            if (slot.isEmpty() || !ItemStack.isSameItemSameTags(slot, stack)) continue;
            int move = Math.min(remaining, stack.getMaxStackSize() - slot.getCount());
            if (move <= 0) continue;
            steps.add(new int[]{i, move});
            remaining -= move;
        }
        for (int i = 0; i < items.size() && remaining > 0; i++) {
            if (!items.get(i).isEmpty()) continue;
            int move = Math.min(remaining, stack.getMaxStackSize());
            steps.add(new int[]{i, move});
            remaining -= move;
        }
        return remaining > 0 ? null : steps;
    }

    /** Dry run of {@link #insert}: a caller can refuse before anything moves. */
    public static boolean canInsert(List<ItemStack> items, ItemStack stack) {
        if (stack.isEmpty()) return true;
        return BagRules.canStore(stack) && plan(items, stack) != null;
    }

    /** Merges then fills in one transaction; the source stack is empty on success. */
    public static boolean insert(List<ItemStack> items, ItemStack stack) {
        if (stack.isEmpty()) return true;
        if (!BagRules.canStore(stack)) return false;
        List<int[]> steps = plan(items, stack);
        if (steps == null) return false;
        for (int[] step : steps) {
            int index = step[0];
            int amount = step[1];
            ItemStack slot = items.get(index);
            if (slot.isEmpty()) {
                items.set(index, stack.split(amount));
            } else {
                // Merging must consume the source stack, or the same items would exist twice.
                slot.grow(amount);
                stack.shrink(amount);
            }
        }
        return stack.isEmpty();
    }

    /** Removes and returns the stack at that slot; the slot becomes empty. */
    public static ItemStack take(List<ItemStack> items, int index) {
        ItemStack stack = items.get(index);
        if (stack.isEmpty()) return ItemStack.EMPTY;
        items.set(index, ItemStack.EMPTY);
        return stack;
    }

    public static boolean isEmpty(List<ItemStack> items) {
        for (ItemStack stack : items) {
            if (!stack.isEmpty()) return false;
        }
        return true;
    }

    private BagContents() {}
}
