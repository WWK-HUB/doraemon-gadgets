package dev.xiaoye.doraemon.equipment;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterials;
import net.minecraft.world.item.ItemStack;

/** Iron mechanics, native armor model and dedicated themed textures; no extra attributes. */
public final class DoraemonArmorItem extends ArmorItem {
    public DoraemonArmorItem(Type type) { super(ArmorMaterials.IRON, type, new Properties()); }
    @Override public String getArmorTexture(ItemStack stack, Entity entity, EquipmentSlot slot, String type) {
        return "doraemon_gadgets:textures/models/armor/doraemon_layer_" + (slot == EquipmentSlot.LEGS ? 2 : 1) + ".png";
    }
}
