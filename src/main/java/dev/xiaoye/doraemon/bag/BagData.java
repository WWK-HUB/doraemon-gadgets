package dev.xiaoye.doraemon.bag;

import dev.xiaoye.doraemon.registry.GadgetRegistry;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import java.util.UUID;

/**
 * All bag state lives in the bag ItemStack: identity, 108 storage slots and the
 * 9 ghost bindings. A chestplate only stores that same stack, so installing and
 * removing a bag never moves or rebuilds its contents.
 */
public final class BagData {
    public static final String ID_KEY = "doraemon_gadgets:bag_id";
    public static final String STORAGE_KEY = "doraemon_gadgets:bag_storage";
    public static final String BINDING_KEY = "doraemon_gadgets:bag_bindings";
    public static final String INSTALLED_KEY = "doraemon_gadgets:installed_bag";
    /** Lookup index mirroring the installed bag's id; never the authority for contents. */
    public static final String INSTALLED_ID_KEY = "doraemon_gadgets:installed_bag_id";

    public static boolean isBag(ItemStack stack) {
        return !stack.isEmpty() && stack.is(GadgetRegistry.BAG.get());
    }

    public static boolean isChestplate(ItemStack stack) {
        return !stack.isEmpty() && !isBag(stack)
                && net.minecraft.world.entity.Mob.getEquipmentSlotForItem(stack) == EquipmentSlot.CHEST;
    }

    /** Unknown or malformed installed data is never overwritten or removed. */
    public static boolean canModify(ItemStack chestplate) {
        if (!isChestplate(chestplate) || chestplate.getCount() != 1) return false;
        CompoundTag tag = chestplate.getTag();
        if (tag == null || !tag.contains(INSTALLED_KEY)) return true;
        if (!tag.contains(INSTALLED_KEY, Tag.TAG_COMPOUND)) return false;
        ItemStack bag = ItemStack.of(tag.getCompound(INSTALLED_KEY));
        return isBag(bag) && bag.getCount() == 1;
    }

    /**
     * Server-side identity assignment. Read paths that must not mutate anything use
     * {@link #idOrNull} instead.
     */
    public static UUID ensureId(ItemStack bag) {
        CompoundTag tag = bag.getOrCreateTag();
        if (!tag.hasUUID(ID_KEY)) tag.putUUID(ID_KEY, UUID.randomUUID());
        return tag.getUUID(ID_KEY);
    }

    public static UUID idOrNull(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        return tag != null && tag.hasUUID(ID_KEY) ? tag.getUUID(ID_KEY) : null;
    }

    public static boolean hasInstalledBag(ItemStack chestplate) {
        return isChestplate(chestplate) && chestplate.hasTag()
                && chestplate.getTag().contains(INSTALLED_KEY, Tag.TAG_COMPOUND);
    }

    public static UUID installedId(ItemStack chestplate) {
        if (!hasInstalledBag(chestplate)) return null;
        CompoundTag tag = chestplate.getTag();
        return tag.hasUUID(INSTALLED_ID_KEY) ? tag.getUUID(INSTALLED_ID_KEY) : null;
    }

    /** The stored bag itself; a fresh stack on every call, so callers must write it back. */
    public static ItemStack installedBag(ItemStack chestplate) {
        if (!hasInstalledBag(chestplate)) return ItemStack.EMPTY;
        ItemStack result = ItemStack.of(chestplate.getTag().getCompound(INSTALLED_KEY));
        result.setCount(1);
        return result;
    }

    /** Stores the whole bag on a chestplate; the chestplate keeps every other tag untouched. */
    public static boolean install(ItemStack chestplate, ItemStack bag) {
        if (!canModify(chestplate) || !isBag(bag) || bag.isEmpty() || hasInstalledBag(chestplate)) return false;
        UUID id = ensureId(bag);
        ItemStack one = bag.copyWithCount(1);
        chestplate.getOrCreateTag().put(INSTALLED_KEY, one.save(new CompoundTag()));
        chestplate.getOrCreateTag().putUUID(INSTALLED_ID_KEY, id);
        bag.shrink(1);
        return true;
    }

    public static ItemStack uninstall(ItemStack chestplate) {
        if (!canModify(chestplate) || !hasInstalledBag(chestplate)) return ItemStack.EMPTY;
        ItemStack result = installedBag(chestplate);
        chestplate.removeTagKey(INSTALLED_KEY);
        chestplate.removeTagKey(INSTALLED_ID_KEY);
        return result;
    }

    public static void readStorage(ItemStack bag, NonNullList<ItemStack> out) {
        ContainerHelper.loadAllItems(bag.getOrCreateTagElement(STORAGE_KEY), out);
    }

    public static void writeStorage(ItemStack bag, NonNullList<ItemStack> contents) {
        ContainerHelper.saveAllItems(bag.getOrCreateTagElement(STORAGE_KEY), contents);
    }

    public static void readBindings(ItemStack bag, NonNullList<ItemStack> out) {
        ContainerHelper.loadAllItems(bag.getOrCreateTagElement(BINDING_KEY), out);
    }

    public static void writeBindings(ItemStack bag, NonNullList<ItemStack> bindings) {
        ContainerHelper.saveAllItems(bag.getOrCreateTagElement(BINDING_KEY), bindings);
    }

    private BagData() {}
}
