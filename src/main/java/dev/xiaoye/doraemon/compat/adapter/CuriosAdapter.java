package dev.xiaoye.doraemon.compat.adapter;

import dev.xiaoye.doraemon.compat.EquipmentCompatAdapter;
import dev.xiaoye.doraemon.registry.GadgetRegistry;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.type.capability.ICurio;

public final class CuriosAdapter implements EquipmentCompatAdapter {
    @Override public void initialize() {
        MinecraftForge.EVENT_BUS.addGenericListener(ItemStack.class, (AttachCapabilitiesEvent<ItemStack> event) -> {
            ItemStack stack = event.getObject();
            if (!stack.is(GadgetRegistry.TAKE_COPTER.get())) return;
            event.addCapability(ResourceLocation.fromNamespaceAndPath("doraemon_gadgets","curio_take_copter"),
                    CuriosApi.createCurioProvider(new ICurio() {
                        @Override public ItemStack getStack() { return stack; }
                        @Override public boolean canEquip(SlotContext context) { return "head".equals(context.identifier()); }
                    }));
        });
    }
    @Override public boolean hasTakeCopter(LivingEntity entity) {
        return CuriosApi.getCuriosInventory(entity).map(inventory -> inventory.findFirstCurio(
                GadgetRegistry.TAKE_COPTER.get()).filter(result -> "head".equals(result.slotContext().identifier())).isPresent()).orElse(false);
    }
}
