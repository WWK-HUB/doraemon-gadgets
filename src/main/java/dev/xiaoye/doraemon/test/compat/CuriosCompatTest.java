package dev.xiaoye.doraemon.test.compat;

import dev.xiaoye.doraemon.compat.CompatManager;
import dev.xiaoye.doraemon.registry.GadgetRegistry;
import dev.xiaoye.doraemon.takecopter.TakeCopterData;
import dev.xiaoye.doraemon.test.CompatGameTests;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.entity.EquipmentSlot;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotContext;

public final class CuriosCompatTest {
    public static void verify(GameTestHelper h) {
        var p=CompatGameTests.player(h);
        p.setItemSlot(EquipmentSlot.HEAD,new ItemStack(Items.DIAMOND_HELMET));
        var inventory=CuriosApi.getCuriosInventory(p).orElseThrow(IllegalStateException::new);
        var head=inventory.getCurios().get("head");
        h.assertTrue(head!=null && head.getStacks().getSlots()>=1,"Head slot absent");
        var stack=new ItemStack(GadgetRegistry.TAKE_COPTER.get());
        var context=new SlotContext("head",p,0,false,true);
        h.assertTrue(CuriosApi.getCurio(stack).map(curio->curio.canEquip(context)).orElse(false),"Copter Curio capability missing");
        h.assertTrue(head.getStacks().insertItem(0,stack,false).isEmpty(),"Curios rejected copter");
        h.assertTrue(CompatManager.hasTakeCopter(p) && TakeCopterData.isEquipped(p)
                && p.getItemBySlot(EquipmentSlot.HEAD).is(Items.DIAMOND_HELMET),"Extra slot replaced native helmet");
        head.getStacks().extractItem(0,1,false);
        h.assertTrue(!TakeCopterData.isEquipped(p),"Removed Curio remained active");
    }
    private CuriosCompatTest() {}
}
