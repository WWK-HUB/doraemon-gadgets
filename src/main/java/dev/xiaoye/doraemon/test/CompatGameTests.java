package dev.xiaoye.doraemon.test;

import com.mojang.authlib.GameProfile;
import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.bag.*;
import dev.xiaoye.doraemon.compat.*;
import dev.xiaoye.doraemon.momotaro.*;
import dev.xiaoye.doraemon.retrieval.*;
import dev.xiaoye.doraemon.registry.GadgetRegistry;
import dev.xiaoye.doraemon.takecopter.TakeCopterData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.gametest.*;
import java.util.UUID;
import java.util.function.Consumer;

@GameTestHolder(DoraemonGadgets.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CompatGameTests {
    public static ServerPlayer player(GameTestHelper h) {
        var p = new ServerPlayer(h.getLevel().getServer(), h.getLevel(), new GameProfile(UUID.randomUUID(), "compat-test")) {
            @Override public void displayClientMessage(net.minecraft.network.chat.Component message, boolean actionBar) {}
        };
        p.connection = new net.minecraft.server.network.ServerGamePacketListenerImpl(p.server,
            new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND) {
                @Override public void send(net.minecraft.network.protocol.Packet<?> packet) {}
            }, p);
        p.getAbilities().mayBuild = true;
        BlockPos pos = h.absolutePos(new BlockPos(1, 2, 1));
        p.setPos(pos.getX() + .5, pos.getY(), pos.getZ() + .5);
        return p;
    }
    @GameTest(template="empty") public static void foreignEquipmentPreservesData(GameTestHelper h) {
        var head = new ItemStack(CompatTestContent.HEAD.get());
        head.getOrCreateTag().putString("foreign:data", "head");
        var before = head.save(new CompoundTag());
        h.assertTrue(TakeCopterData.install(head, new ItemStack(GadgetRegistry.TAKE_COPTER.get())), "Foreign head slot rejected");
        h.assertTrue(!TakeCopterData.uninstall(head).isEmpty() && before.equals(head.save(new CompoundTag())), "Head data changed");
        var chest = new ItemStack(CompatTestContent.CHEST.get());
        chest.getOrCreateTag().putString("foreign:data", "chest"); before = chest.save(new CompoundTag());
        h.assertTrue(BagData.install(chest, new ItemStack(GadgetRegistry.BAG.get())), "Foreign chest slot rejected");
        h.assertTrue(!BagData.uninstall(chest).isEmpty() && before.equals(chest.save(new CompoundTag())), "Chest data changed");
        h.succeed();
    }
    @GameTest(template="empty") public static void capabilityStacksSurviveBagSaveAndBindings(GameTestHelper h) {
        ItemStack item = new ItemStack(CompatTestContent.CAP_ITEM.get(), 16);
        var cap = item.getCapability(ForgeCapabilities.ITEM_HANDLER).orElseThrow(IllegalStateException::new);
        ((net.minecraftforge.items.IItemHandlerModifiable)cap).setStackInSlot(0, new ItemStack(Items.DIAMOND, 7));
        item.getOrCreateTag().putString("foreign:data", "kept");
        var before = item.save(new CompoundTag());
        var bag = new ItemStack(GadgetRegistry.BAG.get());
        var storage = NonNullList.withSize(BagTuning.STORAGE_SIZE, ItemStack.EMPTY);
        storage.set(0, item.copy()); BagData.writeStorage(bag, storage);
        var restored = NonNullList.withSize(BagTuning.STORAGE_SIZE, ItemStack.EMPTY);
        BagData.readStorage(ItemStack.of(bag.save(new CompoundTag())), restored);
        h.assertTrue(before.equals(restored.get(0).save(new CompoundTag())), "ForgeCaps/NBT lost in bag");
        var different=new ItemStack(CompatTestContent.CAP_ITEM.get()); different.setTag(item.getTag().copy());
        h.assertTrue(BagRules.matches(item,item.copy()) && !BagRules.matches(item,different), "Distinct capability state merged despite equal ordinary NBT");
        var slots = NonNullList.withSize(2, ItemStack.EMPTY);
        var source = item.copyWithCount(20);
        h.assertTrue(BagContents.insert(slots, source) && source.isEmpty() && slots.get(0).getCount()==16 && slots.get(1).getCount()==4,
                "Foreign max stack or conservation failed");
        h.succeed();
    }
    @GameTest(template="empty") public static void capabilityExtractionHonorsRestrictions(GameTestHelper h) {
        var p = player(h); var pos = h.absolutePos(new BlockPos(1,1,1));
        h.getLevel().setBlockAndUpdate(pos, CompatTestContent.STORAGE.get().defaultBlockState());
        var be = (CompatTestContent.Storage)h.getLevel().getBlockEntity(pos);
        be.inventory.setStackInSlot(0, new ItemStack(Items.DIAMOND, 12));
        be.inventory.setStackInSlot(1, new ItemStack(Items.EMERALD, 12));
        UUID bag = UUID.randomUUID();
        h.assertTrue(RetrievalContainers.bind(p, bag, pos, "cap"), "Capability binding failed");
        var binding = RetrievalBagData.get(p.server).bag(bag).containers.get(0);
        h.assertTrue(RetrievalContainers.extract(p,binding,0,new ItemStack(Items.DIAMOND),64).isEmpty(), "Container bypassed denied extraction");
        var taken = RetrievalContainers.extract(p,binding,1,new ItemStack(Items.EMERALD),64);
        h.assertTrue(taken.getCount()==3 && be.inventory.getStackInSlot(1).getCount()==9, "Handler extraction limit ignored");
        Consumer<CompatAccessEvent> deny = event -> { if(event.getPlayer()==p) event.setCanceled(true); };
        MinecraftForge.EVENT_BUS.addListener(deny);
        try { h.assertTrue(RetrievalContainers.extract(p,binding,1,new ItemStack(Items.EMERALD),3).isEmpty()
                && be.inventory.getStackInSlot(1).getCount()==9, "Stale permission allowed extraction"); }
        finally { MinecraftForge.EVENT_BUS.unregister(deny); }
        h.succeed();
    }
    @GameTest(template="empty") public static void ordinaryForeignBlocksAreReallyRemoved(GameTestHelper h) {
        var p=player(h); var pos=h.absolutePos(new BlockPos(1,1,1));
        h.getLevel().setBlockAndUpdate(pos,CompatTestContent.SOLID.get().defaultBlockState());
        var area=new RetrievalBagData.AreaBinding(UUID.randomUUID(),"block",h.getLevel().dimension().location(),pos,pos);
        h.assertTrue(RetrievalAreas.retrieveBlocks(p,area,ResourceLocation.fromNamespaceAndPath("doraemon_compat_test","solid"),1)==1
                && h.getLevel().getBlockState(pos).isAir() && p.getInventory().countItem(CompatTestContent.SOLID_ITEM.get())==1,
                "Foreign block transfer failed"); h.succeed();
    }
    @GameTest(template="empty") public static void foreignWorldFluidKeepsIdentityAndConservation(GameTestHelper h) {
        var p=player(h); var source=h.absolutePos(new BlockPos(1,1,1)); var target=source.offset(2,0,0);
        h.getLevel().setBlockAndUpdate(source,CompatTestContent.SOURCE.get().defaultFluidState().createLegacyBlock());
        h.getLevel().setBlockAndUpdate(target,net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
        var area=new RetrievalBagData.AreaBinding(UUID.randomUUID(),"fluid",h.getLevel().dimension().location(),source,source);
        String fluid="doraemon_compat_test:fluid";
        h.assertTrue(RetrievalAreas.sourceAt(h.getLevel(),source).equals(fluid) && RetrievalAreas.fluidIcon(fluid).is(CompatTestContent.BUCKET.get()), "Fluid identity lost");
        h.assertTrue(RetrievalAreas.moveFluid(p,area,fluid,target,Direction.UP) && h.getLevel().getFluidState(source).isEmpty()
                && h.getLevel().getFluidState(target).getType()==CompatTestContent.SOURCE.get(), "World fluid was copied or converted");
        h.assertTrue(!RetrievalAreas.moveFluid(p,area,fluid,source,Direction.UP), "Empty source duplicated fluid"); h.succeed();
    }
    @GameTest(template="empty") public static void foreignMobBindingPersistsAndProtectsOwner(GameTestHelper h) {
        var p=player(h); var mob=CompatTestContent.MOB.get().create(h.getLevel());
        h.assertTrue(MomotaroRules.support(mob)==MomotaroRules.Support.RIDING, "Standard foreign mob not supported");
        h.assertTrue(MomotaroInteractions.apply(h.getLevel(),p,mob)==MomotaroInteractions.TameResult.NEW_TAME, "Binding failed");
        CompoundTag nbt=new CompoundTag(); mob.save(nbt);
        var restored=net.minecraft.world.entity.EntityType.loadEntityRecursive(nbt,h.getLevel(), entity->entity);
        h.assertTrue(MomotaroState.isOwner(restored,p), "Owner UUID lost on reload");
        var event=new net.minecraftforge.event.entity.living.LivingAttackEvent(p,h.getLevel().damageSources().mobAttack(mob),2);
        h.assertTrue(MinecraftForge.EVENT_BUS.post(event), "Owner protection did not intercept damage"); h.succeed();
    }
    private CompatGameTests() {}
    @GameTest(template="empty") public static void foreignNativeRiderKeepsMotionAndSeat(GameTestHelper h) {
        var p=player(h); var mob=CompatTestContent.NATIVE_MOB.get().create(h.getLevel());
        MomotaroState.tame(mob,p);
        h.assertTrue(p.startRiding(mob,true) && MomotaroMount.usesNativeRiding(mob),"Native controlling passenger was not detected");
        var motion=new net.minecraft.world.phys.Vec3(.2,.3,.4); mob.setDeltaMovement(motion);
        MomotaroMount.steer(mob,p);
        h.assertTrue(mob.getDeltaMovement().equals(motion),"Native movement overwritten");
        h.assertTrue(!MomotaroMount.positionRider(mob,p,(entity,x,y,z)->{throw new IllegalStateException("Native seat overridden");}),"Native seat was intercepted");
        p.stopRiding(); h.succeed();
    }
    @GameTest(template="empty") public static void missingReferencesStaySavedAndFailSafely(GameTestHelper h) {
        var p=player(h); var missing=ResourceLocation.fromNamespaceAndPath("removed_mod","dimension");
        var data=dev.xiaoye.doraemon.anywheredoor.WaypointData.get(p.server);
        var waypoint=data.create(p.getUUID(),"missing","keep",missing,new BlockPos(10,80,10),Direction.NORTH);
        var restored=dev.xiaoye.doraemon.anywheredoor.WaypointData.load(data.save(new CompoundTag()));
        h.assertTrue(restored.find(p.getUUID(),waypoint.id()).dimension().equals(missing),"Missing dimension reference erased");
        var area=new RetrievalBagData.AreaBinding(UUID.randomUUID(),"missing",missing,BlockPos.ZERO,BlockPos.ZERO);
        h.assertTrue(RetrievalAreas.level(p,area)==null && RetrievalAreas.scan(p,area).blocks.isEmpty(),"Missing level was accessed");
        var item=new ItemStack(GadgetRegistry.RETRIEVAL_BAG.get()); p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,item);
        UUID bag=RetrievalBagItem.ensureId(item);
        var binding=new RetrievalBagData.EntityBinding(UUID.randomUUID(),UUID.randomUUID(),ResourceLocation.fromNamespaceAndPath("removed_mod","mob"),
                "missing",missing,BlockPos.ZERO,10,10);
        binding.storedEntity=new CompoundTag(); binding.storedEntity.putString("id","removed_mod:mob");
        binding.storedEntity.putUUID("UUID",binding.entityId); binding.storedEntity.putString("foreign:data","preserve");
        CompoundTag before=binding.save();
        h.assertTrue(!RetrievalEntities.release(p,bag,binding,h.absolutePos(new BlockPos(1,1,1)),Direction.UP)
                && before.equals(binding.save()),"Unresolvable entity data lost or released"); h.succeed();
    }
    @GameTest(template="empty") public static void orchestraUsesRegisteredEffectsAndAudienceTags(GameTestHelper h) {
        var orchestra=GadgetRegistry.ORCHESTRA_ENTITY.get().create(h.getLevel());
        var mob=CompatTestContent.MOB.get().create(h.getLevel());
        var position=net.minecraft.world.phys.Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(1,2,1)));
        orchestra.setPos(position); mob.setPos(position.add(1,0,0)); mob.setNoAi(true);
        h.getLevel().addFreshEntity(mob);
        int index=dev.xiaoye.doraemon.orchestra.OrchestraEntity.effectChoices().indexOf(CompatTestContent.EXTRA_EFFECT.get());
        h.assertTrue(index>=3,"Datapack effect was not selectable");
        orchestra.setBuff(index); var saved=orchestra.saveConfiguration();
        orchestra.applyAudienceBuff();
        h.assertTrue(mob.hasEffect(CompatTestContent.EXTRA_EFFECT.get()),"Foreign LivingEntity did not receive registered effect");
        orchestra.setBuff(0); orchestra.loadConfiguration(saved);
        h.assertTrue(orchestra.selectedEffect()==CompatTestContent.EXTRA_EFFECT.get(),"Custom effect identity lost on reload");
        mob.discard(); h.succeed();
    }
}
