package dev.xiaoye.doraemon.takecopter;

import dev.xiaoye.doraemon.equipment.GadgetEquipment;
import dev.xiaoye.doraemon.equipment.HeadAttachments;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

public final class TakeCopterData {
    public static final String KEY = "doraemon_gadgets:take_copter";
    public static boolean isHelmet(ItemStack stack) {
        return HeadAttachments.isHeadEquipment(stack);
    }
    public static boolean isInstalled(ItemStack helmet) {
        return HeadAttachments.has(helmet, HeadAttachments.Type.TAKE_COPTER);
    }
    public static boolean isEquipped(LivingEntity entity) {
        return GadgetEquipment.head(entity, HeadAttachments.Type.TAKE_COPTER) != null;
    }
    public static boolean install(ItemStack helmet, ItemStack copter) {
        return HeadAttachments.Type.of(copter) == HeadAttachments.Type.TAKE_COPTER && HeadAttachments.install(helmet, copter);
    }
    public static ItemStack uninstall(ItemStack helmet) {
        return HeadAttachments.remove(helmet, HeadAttachments.Type.TAKE_COPTER);
    }
    private TakeCopterData() {}
}
