package dev.xiaoye.doraemon.compat.adapter;

import dev.xiaoye.doraemon.compat.EquipmentCompatAdapter;
import dev.xiaoye.doraemon.bag.BagData;
import dev.xiaoye.doraemon.equipment.GadgetEquipment;
import dev.xiaoye.doraemon.equipment.HeadAttachments;
import java.util.ArrayList;
import java.util.List;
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
            if (HeadAttachments.Type.of(stack) == null && !BagData.isBag(stack)) return;
            event.addCapability(ResourceLocation.fromNamespaceAndPath("doraemon_gadgets","curio_take_copter"),
                    CuriosApi.createCurioProvider(new ICurio() {
                        @Override public ItemStack getStack() { return stack; }
                        @Override public boolean canEquip(SlotContext context) {
                            return BagData.isBag(stack) ? context.identifier().equals("belt") || context.identifier().equals("back")
                                    : context.identifier().equals("hat") || context.identifier().equals("head");
                        }
                        @Override public void onEquip(SlotContext context, ItemStack previous) { identify(context); }
                        @Override public void curioTick(SlotContext context) { identify(context); }
                        private void identify(SlotContext context) {
                            if (!context.cosmetic() && !context.entity().level().isClientSide && BagData.isBag(stack))
                                BagData.ensureId(stack);
                        }
                    }));
        });
    }
    @Override public List<GadgetEquipment.Equipped> equipped(LivingEntity entity) {
        var result = new ArrayList<GadgetEquipment.Equipped>();
        CuriosApi.getCuriosInventory(entity).ifPresent(inventory -> {
            // Prefer existing hat slots; no duplicate hat slot is added by this mod.
            for (String id : new String[]{"hat", "head", "belt", "back"}) {
                var handler = inventory.getCurios().get(id);
                if (handler == null) continue;
                var stacks = handler.getStacks();
                for (int i = 0; i < stacks.getSlots(); i++) {
                    ItemStack stack = stacks.getStackInSlot(i);
                    if (stack.isEmpty()) continue;
                    final int index = i;
                    boolean visible = handler.getRenders().get(i)
                            && handler.getCosmeticStacks().getStackInSlot(i).isEmpty();
                    result.add(new GadgetEquipment.Equipped(stack, GadgetEquipment.Source.ACCESSORY, id, i, visible,
                            updated -> {
                                // A stale bag menu must never put a removed accessory back into its slot.
                                if (stacks.getStackInSlot(index) == stack) stacks.setStackInSlot(index, updated);
                            }));
                }
            }
        });
        return result;
    }
}
