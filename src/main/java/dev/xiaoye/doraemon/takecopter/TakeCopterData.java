package dev.xiaoye.doraemon.takecopter;

import dev.xiaoye.doraemon.registry.GadgetRegistry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;

public final class TakeCopterData {
    public static final String KEY = "doraemon_gadgets:take_copter";
    public static boolean isHelmet(ItemStack stack) {
        return !stack.isEmpty() && !stack.is(GadgetRegistry.TAKE_COPTER.get()) && !stack.is(GadgetRegistry.STONE_HAT.get())
                && net.minecraft.world.entity.Mob.getEquipmentSlotForItem(stack) == EquipmentSlot.HEAD;
    }
    public static boolean isInstalled(ItemStack helmet) {
        return isHelmet(helmet) && helmet.hasTag() && helmet.getTag().contains(KEY, Tag.TAG_COMPOUND)
                && ItemStack.of(helmet.getTag().getCompound(KEY)).is(GadgetRegistry.TAKE_COPTER.get());
    }
    public static boolean isEquipped(LivingEntity entity) {
        ItemStack head = entity.getItemBySlot(EquipmentSlot.HEAD);
        return head.is(GadgetRegistry.TAKE_COPTER.get()) || isInstalled(head)
                || dev.xiaoye.doraemon.compat.CompatManager.hasTakeCopter(entity);
    }
    public static boolean install(ItemStack helmet, ItemStack copter) {
        if (!isHelmet(helmet) || !copter.is(GadgetRegistry.TAKE_COPTER.get())
                || (helmet.hasTag() && helmet.getTag().contains(KEY))) return false;
        ItemStack one = copter.copyWithCount(1);
        helmet.getOrCreateTag().put(KEY, one.save(new CompoundTag()));
        copter.shrink(1);
        return true;
    }
    public static ItemStack uninstall(ItemStack helmet) {
        if (!isInstalled(helmet)) return ItemStack.EMPTY;
        ItemStack result = ItemStack.of(helmet.getTag().getCompound(KEY));
        result.setCount(1);
        helmet.removeTagKey(KEY);
        return result;
    }
    private TakeCopterData() {}
}
