package dev.xiaoye.doraemon.test.compat;

import dev.xiaoye.doraemon.compat.CompatManager;
import dev.xiaoye.doraemon.registry.GadgetRegistry;
import dev.xiaoye.doraemon.takecopter.TakeCopterData;
import dev.xiaoye.doraemon.takecopter.FlightConditions;
import dev.xiaoye.doraemon.takecopter.FlightController;
import dev.xiaoye.doraemon.takecopter.FlightTuning;
import dev.xiaoye.doraemon.stonehat.StoneHatState;
import dev.xiaoye.doraemon.equipment.GadgetEquipment;
import dev.xiaoye.doraemon.equipment.HeadAttachments;
import dev.xiaoye.doraemon.bag.*;
import dev.xiaoye.doraemon.test.CompatGameTests;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import java.util.UUID;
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
        h.assertTrue(FlightConditions.canThrust(p) && GadgetEquipment.head(p,HeadAttachments.Type.TAKE_COPTER).source()
                ==GadgetEquipment.Source.ACCESSORY,"Accessory did not reach flight conditions");
        TakeCopterData.install(p.getItemBySlot(EquipmentSlot.HEAD),new ItemStack(GadgetRegistry.TAKE_COPTER.get()));
        p.setOnGround(true);p.setDeltaMovement(Vec3.ZERO);
        FlightController.input(p,true,0,0);
        FlightController.tick(new TickEvent.PlayerTickEvent(TickEvent.Phase.END,p));
        h.assertTrue(FlightController.isThrusting(p) && Math.abs(p.getDeltaMovement().y-FlightTuning.NET_UP_ACCELERATION)<1e-8,
                "Duplicate helmet + Curios equipment stacked lift");
        TakeCopterData.uninstall(p.getItemBySlot(EquipmentSlot.HEAD));
        head.getStacks().extractItem(0,1,false);
        h.assertTrue(!TakeCopterData.isEquipped(p),"Removed Curio remained active");
        FlightController.tick(new TickEvent.PlayerTickEvent(TickEvent.Phase.END,p));
        h.assertTrue(!FlightController.isThrusting(p),"Removing Curio did not end thrust");
        FlightController.logout(new PlayerEvent.PlayerLoggedOutEvent(p));
        ItemStack hat=new ItemStack(GadgetRegistry.STONE_HAT.get());
        h.assertTrue(CuriosApi.getCurio(hat).map(curio->curio.canEquip(new SlotContext("hat",p,0,false,true)))
                .orElse(false),"Existing hat slot compatibility missing");
        h.assertTrue(head.getStacks().insertItem(0,hat,false).isEmpty(),"Head slot rejected Stone Hat");
        StoneHatState.install(p.getItemBySlot(EquipmentSlot.HEAD),new ItemStack(GadgetRegistry.STONE_HAT.get()));
        var zombie=EntityType.ZOMBIE.create(h.getLevel());zombie.setTarget(p);
        h.assertTrue(StoneHatState.isIgnored(p) && zombie.getTarget()==null,"Curios Stone Hat did not invoke mob targeting rules");
        StoneHatState.reveal(p);
        for(int i=0;i<99;i++)StoneHatState.tick(p);
        h.assertTrue(!StoneHatState.isIgnored(p),"Duplicate hats shortened attack exposure");
        StoneHatState.tick(p);
        h.assertTrue(StoneHatState.isIgnored(p),"Stone Hat did not restore existing effect");
        StoneHatState.uninstall(p.getItemBySlot(EquipmentSlot.HEAD));head.getStacks().extractItem(0,1,false);
        h.assertTrue(!StoneHatState.isActive(p),"Removed Stone Hat remained active");
        StoneHatState.clear(p);
    }

    public static void verifyBags(GameTestHelper h) {
        var p=CompatGameTests.player(h);
        var inventory=CuriosApi.getCuriosInventory(p).orElseThrow(IllegalStateException::new);
        for(String slot:new String[]{"belt","back"}) {
            var handler=inventory.getCurios().get(slot);
            h.assertTrue(handler!=null && handler.getStacks().getSlots()>=1,slot+" slot absent");
            ItemStack bag=new ItemStack(GadgetRegistry.BAG.get());UUID id=BagData.ensureId(bag);
            var storage=NonNullList.withSize(BagTuning.STORAGE_SIZE,ItemStack.EMPTY);
            ItemStack bound=new ItemStack(GadgetRegistry.TAKE_COPTER.get());bound.setHoverName(net.minecraft.network.chat.Component.literal("Bound gadget"));
            storage.set(107,new ItemStack(Items.DIAMOND,9));storage.set(3,bound.copy());BagData.writeStorage(bag,storage);
            var bindings=NonNullList.withSize(BagTuning.BINDING_COUNT,ItemStack.EMPTY);bindings.set(0,bound.copy());BagData.writeBindings(bag,bindings);
            h.assertTrue(handler.getStacks().insertItem(0,bag,false).isEmpty(),slot+" rejected bag");
            h.assertTrue(BagLocator.isWorn(p) && id.equals(BagLocator.select(p))
                    && GadgetEquipment.bag(p).slot().equals(slot),"Bag source not resolved");
            BagHandle handle=BagHandle.open(p,id);
            h.assertTrue(handle!=null && handle.storage().get(107).getCount()==9 && BagRules.matches(bound,handle.binding(0)),
                    "Accessory bag contents/bindings lost");
            BagService.openWorn(p);
            h.assertTrue(p.containerMenu instanceof BagMenu,"Accessory bag cannot open original GUI");
            p.closeContainer();
            BagQuickSlots.use(p,1);
            h.assertTrue(BagRules.matches(bound,p.getMainHandItem()),"Accessory quick slot did not retrieve the bound gadget");
            BagQuickSlots.use(p,1);
            h.assertTrue(p.getMainHandItem().isEmpty(),"Accessory quick slot did not put the gadget back");
            ItemStack saved=ItemStack.of(handler.getStacks().getStackInSlot(0).save(new CompoundTag()));
            handler.getStacks().setStackInSlot(0,saved);
            h.assertTrue(BagHandle.open(p,id).storage().get(107).getCount()==9,"Bag save/reload lost storage");
            var stale=BagHandle.open(p,id);handler.getStacks().extractItem(0,1,false);
            h.assertTrue(!stale.accessible() && BagLocator.find(p,id)==null && !BagLocator.isWorn(p),"Removed accessory bag remained accessible");
            stale.flush();
            h.assertTrue(handler.getStacks().getStackInSlot(0).isEmpty(),"Stale menu recreated removed bag");
            BagState.forget(p.getUUID());
        }
        ItemStack beltBag=new ItemStack(GadgetRegistry.BAG.get());UUID beltId=BagData.ensureId(beltBag);
        ItemStack backBag=new ItemStack(GadgetRegistry.BAG.get());UUID backId=BagData.ensureId(backBag);
        inventory.getCurios().get("belt").getStacks().setStackInSlot(0,beltBag);
        inventory.getCurios().get("back").getStacks().setStackInSlot(0,backBag);
        h.assertTrue(beltId.equals(BagLocator.select(p)) && BagLocator.carriedCount(p)==2,"Belt preference or bag count wrong");
        BagState.opened(p.getUUID(),backId);
        h.assertTrue(backId.equals(BagLocator.select(p)),"Most recently opened accessory bag preference lost");
        inventory.getCurios().get("back").getStacks().setStackInSlot(0,ItemStack.EMPTY);
        h.assertTrue(beltId.equals(BagLocator.select(p)),"Removed remembered bag masked live belt bag");
        BagState.forget(p.getUUID());
    }

    public static void verifyLifecycle(GameTestHelper h) {
        var p=CompatGameTests.player(h);
        var inventory=CuriosApi.getCuriosInventory(p).orElseThrow(IllegalStateException::new);
        inventory.getCurios().get("head").getStacks().setStackInSlot(0,new ItemStack(GadgetRegistry.TAKE_COPTER.get()));
        var saved=inventory.saveInventory(false);
        inventory.getCurios().get("head").getStacks().setStackInSlot(0,ItemStack.EMPTY);
        h.assertTrue(!TakeCopterData.isEquipped(p),"Cleared Curios inventory stayed active");
        inventory.loadInventory(saved);
        h.assertTrue(TakeCopterData.isEquipped(p),"Curios inventory save/reload lost functional gear");
        var head=inventory.getCurios().get("head");
        head.getCosmeticStacks().setStackInSlot(0,new ItemStack(GadgetRegistry.STONE_HAT.get()));
        h.assertTrue(!StoneHatState.isActive(p),"Cosmetic Stone Hat activated a gameplay effect");
        head.getRenders().set(0,false);
        h.assertTrue(!GadgetEquipment.head(p,HeadAttachments.Type.TAKE_COPTER).visible() && TakeCopterData.isEquipped(p),
                "Render toggle changed gameplay or remained visible");
        p.setOnGround(true);FlightController.input(p,true,0,0);FlightController.tick(new TickEvent.PlayerTickEvent(TickEvent.Phase.END,p));
        FlightController.changedDimension(new PlayerEvent.PlayerChangedDimensionEvent(p,p.level().dimension(),net.minecraft.world.level.Level.NETHER));
        h.assertTrue(!FlightController.isThrusting(p) && TakeCopterData.isEquipped(p),"Dimension change retained stale thrust or lost equipment");
        FlightController.death(new LivingDeathEvent(p,p.level().damageSources().generic()));
        h.assertTrue(!FlightController.isThrusting(p),"Death retained thrust");
        FlightController.logout(new PlayerEvent.PlayerLoggedOutEvent(p));
        FlightController.login(new PlayerEvent.PlayerLoggedInEvent(p));
        h.assertTrue(!FlightController.isThrusting(p) && FlightConditions.canThrust(p),"Relog retained stale input or broke accessory eligibility");
        var second=CompatGameTests.player(h);
        h.assertTrue(!TakeCopterData.isEquipped(second) && !StoneHatState.isActive(second) && BagLocator.select(second)==null,
                "Equipment state leaked into another multiplayer player");
        FlightController.logout(new PlayerEvent.PlayerLoggedOutEvent(p));StoneHatState.clear(p);
    }
    public static void verifyDurability(GameTestHelper h) {
        var p=CompatGameTests.player(h);p.getAbilities().instabuild=false;
        var head=CuriosApi.getCuriosInventory(p).orElseThrow(IllegalStateException::new).getCurios().get("head").getStacks();
        ItemStack hat=new ItemStack(GadgetRegistry.STONE_HAT.get());hat.setDamageValue(163);
        h.assertTrue(head.insertItem(0,hat,false).isEmpty(),"Stone Hat accessory rejected");
        for(int i=0;i<30;i++)StoneHatState.updateArmor(p);
        h.assertTrue(p.getArmorValue()==2,"Accessory Stone Hat must supply two armor points without stacking");
        StoneHatState.damageArmor(p,8);
        h.assertTrue(head.getStackInSlot(0).isEmpty()&&!StoneHatState.isActive(p)&&p.getArmorValue()==0,
                "Broken accessory Stone Hat or armor bonus remained active");
        ItemStack copter=new ItemStack(GadgetRegistry.TAKE_COPTER.get());copter.setDamageValue(1199);
        h.assertTrue(head.insertItem(0,copter,false).isEmpty(),"Copter accessory rejected");
        for(int i=0;i<20;i++)dev.xiaoye.doraemon.equipment.GadgetDurability.flightTick(p);
        h.assertTrue(head.getStackInSlot(0).isEmpty()&&!TakeCopterData.isEquipped(p),"Broken accessory copter remained equipped");
        h.assertTrue(p.getItemBySlot(EquipmentSlot.HEAD).isEmpty(),"Accessory wear modified native equipment");
        StoneHatState.clear(p);
    }
    private CuriosCompatTest() {}
}
