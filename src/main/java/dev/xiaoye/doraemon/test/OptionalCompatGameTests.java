package dev.xiaoye.doraemon.test;

import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.compat.CompatManager;
import net.minecraft.gametest.framework.*;
import net.minecraftforge.gametest.*;
import net.minecraftforge.fml.ModList;

/** Only an installed, enabled API is allowed to resolve its test class. */
@GameTestHolder(DoraemonGadgets.MOD_ID)
@PrefixGameTestTemplate(false)
public final class OptionalCompatGameTests {
    @GameTest(template="empty") public static void coldSweatLifecycle(GameTestHelper h) { check(h,"cold_sweat","ColdSweatCompatTest"); }
    @GameTest(template="empty") public static void toughAsNailsLifecycle(GameTestHelper h) { check(h,"toughasnails","ToughAsNailsCompatTest"); }
    @GameTest(template="empty") public static void curiosHeadSlot(GameTestHelper h) { check(h,"curios","CuriosCompatTest"); }
    @GameTest(template="empty", batch="equipment") public static void curiosBagSlots(GameTestHelper h) { check(h,"curios","CuriosCompatTest","verifyBags"); }
    @GameTest(template="empty", batch="equipment") public static void curiosEquipmentLifecycle(GameTestHelper h) { check(h,"curios","CuriosCompatTest","verifyLifecycle"); }
    @GameTest(template="empty", batch="equipment") public static void curiosGadgetDurability(GameTestHelper h) { check(h,"curios","CuriosCompatTest","verifyDurability"); }
    private static void check(GameTestHelper h,String mod,String name) {
        check(h,mod,name,"verify");
    }
    private static void check(GameTestHelper h,String mod,String name,String method) {
        if (!ModList.get().isLoaded(mod)) {
            h.assertTrue("ABSENT".equals(CompatManager.statuses().get(mod).state()), "Missing dependency resolved an adapter");
            h.succeed(); return;
        }
        String state=CompatManager.statuses().get(mod).state();
        if(state.equals("DISABLED") || state.equals("UNSUPPORTED_VERSION")) { h.succeed(); return; }
        h.assertTrue("ENABLED".equals(state), "Adapter not enabled: "+CompatManager.statuses().get(mod));
        try { Class.forName("dev.xiaoye.doraemon.test.compat."+name).getMethod(method,GameTestHelper.class).invoke(null,h); }
        catch (ReflectiveOperationException failure) { throw new IllegalStateException("Optional API test failed",failure); }
        h.succeed();
    }
    private OptionalCompatGameTests() {}
}
