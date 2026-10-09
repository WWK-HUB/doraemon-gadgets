package dev.xiaoye.doraemon.equipment;

import dev.xiaoye.doraemon.bag.BagData;
import dev.xiaoye.doraemon.compat.CompatManager;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import java.util.List;
import java.util.function.Consumer;

/** Resolve one authoritative source from live equipment, without cached equipped flags. */
public final class GadgetEquipment {
    public enum Source { ARMOR, ATTACHMENT, ACCESSORY }
    /** stack is the live carrier; accessory writes go through its framework's slot handler. */
    public record Equipped(ItemStack stack, Source source, String slot, int index,
                           boolean visible, Consumer<ItemStack> commit) {}
    private static final Consumer<ItemStack> IN_PLACE = stack -> {};

    public static List<Equipped> accessories(LivingEntity entity) { return CompatManager.equipment(entity); }

    public static Equipped head(LivingEntity entity, HeadAttachments.Type type) {
        ItemStack head = entity.getItemBySlot(EquipmentSlot.HEAD);
        if (head.is(type.item())) return nativeSlot(head, Source.ARMOR, "head");
        if (HeadAttachments.has(head, type)) return nativeSlot(head, Source.ATTACHMENT, "head");
        for (Equipped equipped : accessories(entity)) {
            if (!equipped.slot().equals("hat") && !equipped.slot().equals("head")) continue;
            if (equipped.stack().is(type.item()) || HeadAttachments.has(equipped.stack(), type)) return equipped;
        }
        return null;
    }

    public static Equipped bag(LivingEntity entity) {
        ItemStack chest = entity.getItemBySlot(EquipmentSlot.CHEST);
        if (BagData.isBag(chest)) return nativeSlot(chest, Source.ARMOR, "chest");
        if (BagData.hasInstalledBag(chest)) return nativeSlot(chest, Source.ATTACHMENT, "chest");
        for (Equipped equipped : accessories(entity))
            if (BagData.isBag(equipped.stack()) && (equipped.slot().equals("belt") || equipped.slot().equals("back")))
                return equipped;
        return null;
    }

    private static Equipped nativeSlot(ItemStack stack, Source source, String slot) {
        return new Equipped(stack, source, slot, 0, true, IN_PLACE);
    }
    private GadgetEquipment() {}
}
