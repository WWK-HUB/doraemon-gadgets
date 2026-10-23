package dev.xiaoye.doraemon.test;

import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.registry.GadgetRegistry;
import dev.xiaoye.doraemon.timecloth.*;
import dev.xiaoye.doraemon.compat.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.*;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.*;
import net.minecraftforge.gametest.*;
import java.util.*;

@GameTestHolder(DoraemonGadgets.MOD_ID)
@PrefixGameTestTemplate(false)
public final class TimeClothGameTests {
    private static final List<io.netty.channel.embedded.EmbeddedChannel> transports = new ArrayList<>();
    @AfterBatch(batch="timecloth") public static void closeTransports(net.minecraft.server.level.ServerLevel level) {
        for (var transport : transports) transport.finishAndReleaseAll();
        transports.clear();
    }
    private static ItemStack cloth() { return new ItemStack(GadgetRegistry.TIME_CLOTH.get()); }
    private static ServerPlayer player(GameTestHelper h) { return player(h, true); }
    private static ServerPlayer player(GameTestHelper h, boolean connected) {
        var p = new ServerPlayer(h.getLevel().getServer(), h.getLevel(), new com.mojang.authlib.GameProfile(UUID.randomUUID(), "time-cloth-test"));
        var connection = new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND) {
            @Override public void send(net.minecraft.network.protocol.Packet<?> packet) {}
            @Override public boolean isConnected() { return connected; }
        };
        transports.add(new io.netty.channel.embedded.EmbeddedChannel(connection));
        p.connection = new net.minecraft.server.network.ServerGamePacketListenerImpl(h.getLevel().getServer(), connection, p);
        p.setPos(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(8,2,7))));
        p.getAbilities().instabuild = false; p.getInventory().selected = 0;
        p.setItemInHand(InteractionHand.MAIN_HAND, cloth()); return p;
    }
    private static TimeClothMenu menu(GameTestHelper h, ServerPlayer p, ItemStack target) {
        var menu = new TimeClothMenu(37, p.getInventory(), 0);
        p.containerMenu = menu; menu.slots.get(0).set(target); menu.broadcastChanges(); return menu;
    }
    private static ItemStack tool(int damage) { var stack = new ItemStack(Items.IRON_PICKAXE); stack.setDamageValue(damage); return stack; }
    private static InteractionResult block(GameTestHelper h, ServerPlayer p, BlockState state, boolean forward) {
        var pos = h.absolutePos(new BlockPos(8,2,8));
        h.getLevel().setBlockAndUpdate(pos.below(), Blocks.FARMLAND.defaultBlockState());
        h.getLevel().setBlockAndUpdate(pos,state);
        p.getCooldowns().removeCooldown(GadgetRegistry.TIME_CLOTH.get()); TimeClothItem.setForward(p.getMainHandItem(),forward);
        return GadgetRegistry.TIME_CLOTH.get().useOn(new UseOnContext(p,InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(pos),Direction.UP,pos,false)));
    }
    private static <T extends Animal> T animal(GameTestHelper h, EntityType<T> type) {
        T animal = type.create(h.getLevel()); animal.setPos(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(8,2,8))));
        animal.setNoAi(true); h.getLevel().addFreshEntity(animal); return animal;
    }
    @GameTest(template="door_arena",batch="timecloth") public static void modeAndDurabilitySurviveStackSave(GameTestHelper h) {
        var red=cloth(); h.assertTrue(red.getMaxDamage()==256 && red.getMaxStackSize()==1 && !TimeClothItem.forward(red),"Default red cloth, 256 durability");
        red.setDamageValue(19); TimeClothItem.setForward(red,true);
        var load=ItemStack.of(red.save(new net.minecraft.nbt.CompoundTag()));
        h.assertTrue(TimeClothItem.forward(load) && load.getDamageValue()==19,"Mode and wear persist"); h.succeed();
    }
    @GameTest(template="door_arena",batch="timecloth") public static void airFlipCostsNothingAndOpensStandardMenu(GameTestHelper h) {
        var p=player(h); p.setShiftKeyDown(true);
        GadgetRegistry.TIME_CLOTH.get().use(h.getLevel(),p,InteractionHand.MAIN_HAND);
        h.assertTrue(TimeClothItem.forward(p.getMainHandItem()) && p.getMainHandItem().getDamageValue()==0,"Flip is free");
        p.getCooldowns().removeCooldown(GadgetRegistry.TIME_CLOTH.get()); p.setShiftKeyDown(false);
        GadgetRegistry.TIME_CLOTH.get().use(h.getLevel(),p,InteractionHand.MAIN_HAND);
        h.assertTrue(p.containerMenu instanceof TimeClothMenu,"Air use opens native menu"); p.closeContainer();h.succeed();
    }
    @GameTest(template="door_arena",batch="timecloth") public static void repairChangesOnlyOwnDamageAndRejectsReplay(GameTestHelper h) {
        var p=player(h);var target=tool(160); target.setHoverName(net.minecraft.network.chat.Component.literal("Kept"));
        target.enchant(net.minecraft.world.item.enchantment.Enchantments.UNBREAKING,3);
        target.getOrCreateTag().putString("other_mod:payload","unchanged"); var original=target.getTag().copy();
        var m=menu(h,p,target);int revision=m.revision();
        h.assertTrue(m.clickMenuButton(p,revision),"Repair accepted");
        original.putInt("Damage",97);
        h.assertTrue(m.target()==target && target.getDamageValue()==97 && original.equals(target.getTag()),"Same stack, exactly 25 percent rounded up, all other data retained");
        h.assertTrue(p.getMainHandItem().getDamageValue()==8,"Repair costs eight");
        h.assertTrue(!m.clickMenuButton(p,revision) && target.getDamageValue()==97,"Repeated packet cannot replay the same revision");
        m.removed(p);h.succeed();
    }
    @GameTest(template="door_arena",batch="timecloth") public static void blueWearNeverDestroysAndLimitsCostNothing(GameTestHelper h) {
        var p=player(h);TimeClothItem.setForward(p.getMainHandItem(),true);var target=tool(240);var m=menu(h,p,target);
        h.assertTrue(m.clickMenuButton(p,m.revision()),"Wear accepted");
        h.assertTrue(target.getDamageValue()==249 && target.getCount()==1,"Last safe wear point is max minus one");
        h.assertTrue(!m.preview().ready(),"Further wear unavailable");
        m.removed(p);h.succeed();
    }
    @GameTest(template="door_arena",batch="timecloth") public static void fullRepairSelfAndInsufficientClothDoNothing(GameTestHelper h) {
        var p=player(h);var m=menu(h,p,tool(0));
        h.assertTrue(!m.clickMenuButton(p,m.revision()) && p.getMainHandItem().getDamageValue()==0,"Full tool costs nothing");
        h.assertTrue(!m.slots.get(0).mayPlace(cloth()),"Another cloth cannot enter input");
        m.slots.get(0).set(tool(200));m.broadcastChanges();p.getMainHandItem().setDamageValue(250);
        h.assertTrue(!m.clickMenuButton(p,m.revision()) && m.target().getDamageValue()==200,"Insufficient cloth causes no mutation");
        m.removed(p);h.succeed();
    }
    @GameTest(template="door_arena",batch="timecloth") public static void changedInputRejectsStalePreview(GameTestHelper h) {
        var p=player(h);var m=menu(h,p,tool(100));int old=m.revision();var replacement=tool(180);m.slots.get(0).set(replacement);
        h.assertTrue(!m.clickMenuButton(p,old) && replacement.getDamageValue()==180,"Moved input invalidates old preview");
        h.assertTrue(p.getMainHandItem().getDamageValue()==0,"Stale request does not wear cloth");m.removed(p);h.succeed();
    }
    @GameTest(template="door_arena",batch="timecloth") public static void quickMoveCloseAndLockedClothNeverDuplicate(GameTestHelper h) {
        var p=player(h);var target=tool(150);p.getInventory().setItem(9,target);var m=menu(h,p,ItemStack.EMPTY);
        m.quickMoveStack(p,1);h.assertTrue(m.target().is(Items.IRON_PICKAXE) && m.target().getDamageValue()==150 && p.getInventory().getItem(9).isEmpty(),"Shift transfer conserves one tool");
        m.clicked(0,0,ClickType.SWAP,p);h.assertTrue(m.target().is(Items.IRON_PICKAXE),"Hotbar swap cannot replace locked cloth");
        m.removed(p);m.removed(p);
        h.assertTrue(p.getInventory().countItem(Items.IRON_PICKAXE)==1 && p.getInventory().countItem(GadgetRegistry.TIME_CLOTH.get())==1,"Closing twice returns one tool and keeps one cloth");h.succeed();
    }
    @GameTest(template="door_arena",batch="timecloth") public static void fullInventoryCloseDropsExactlyOneTarget(GameTestHelper h) {
        var p=player(h);var m=menu(h,p,tool(100));for(int i=1;i<36;i++)p.getInventory().setItem(i,new ItemStack(Items.COBBLESTONE,64));
        var box=p.getBoundingBox().inflate(5);long before=h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,box).stream().filter(e->e.getItem().is(Items.IRON_PICKAXE)).count();
        m.removed(p);m.removed(p);
        long after=h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,box).stream().filter(e->e.getItem().is(Items.IRON_PICKAXE)).count();
        h.assertTrue(after-before==1,"Full inventory drops one real input, never loses or duplicates it");h.succeed();
    }
    @GameTest(template="door_arena",batch="timecloth") public static void brokenSourceInvalidatesMenuAndStillReturnsInput(GameTestHelper h) {
        var p=player(h);var m=menu(h,p,tool(100));p.getInventory().setItem(0,cloth());
        h.assertTrue(!m.stillValid(p) && !m.clickMenuButton(p,m.revision()),"A replacement cloth cannot inherit the session");
        m.removed(p);h.assertTrue(p.getInventory().countItem(Items.IRON_PICKAXE)==1,"Invalidated session returns input");h.succeed();
    }
    @GameTest(template="door_arena",batch="timecloth") public static void allFiveCropsMoveOneStageAndKeepFarmland(GameTestHelper h) {
        var p=player(h);for(Block crop:new Block[]{Blocks.WHEAT,Blocks.CARROTS,Blocks.POTATOES,Blocks.BEETROOTS,Blocks.NETHER_WART}) {
            var old=crop.defaultBlockState();var plan=TimeClothChanges.block(old,true);
            h.assertTrue(plan.ready() && plan.state().getBlock()==crop && plan.cost()==1,"Crop advances one stage: "+crop);
            var back=TimeClothChanges.block(plan.state(),false);h.assertTrue(back.ready() && back.state().equals(old),"Reverse returns exact crop state");
        }
        block(h,p,Blocks.WHEAT.defaultBlockState(),true);var pos=h.absolutePos(new BlockPos(8,2,8));
        h.assertTrue(h.getLevel().getBlockState(pos).getValue(CropBlock.AGE)==1 && h.getLevel().getBlockState(pos.below()).is(Blocks.FARMLAND),"Actual click preserves planted position and farmland");
        h.assertTrue(p.getMainHandItem().getDamageValue()==1,"Crop costs one");h.succeed();
    }
    @GameTest(template="door_arena",batch="timecloth") public static void cropLimitsSneakAndUnsupportedHaveNoWear(GameTestHelper h) {
        var p=player(h);block(h,p,Blocks.WHEAT.defaultBlockState(),false);
        block(h,p,Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE,7),true);
        block(h,p,Blocks.STONE.defaultBlockState(),true);
        p.setShiftKeyDown(true);block(h,p,Blocks.WHEAT.defaultBlockState(),true);
        h.assertTrue(p.getMainHandItem().getDamageValue()==0,"Limits, unsupported and sneak-on-block cause no wear");h.succeed();
    }
    @GameTest(template="door_arena",batch="timecloth") public static void copperSlabsStairsKeepAllPropertiesAndWaxIsSafe(GameTestHelper h) {
        BlockState stairs=Blocks.CUT_COPPER_STAIRS.defaultBlockState().setValue(StairBlock.FACING,Direction.EAST)
                .setValue(StairBlock.HALF,Half.TOP).setValue(StairBlock.SHAPE,StairsShape.INNER_LEFT).setValue(StairBlock.WATERLOGGED,true);
        var next=TimeClothChanges.block(stairs,true);h.assertTrue(next.ready() && next.state().is(Blocks.EXPOSED_CUT_COPPER_STAIRS),"Copper advances");
        h.assertTrue(TimeClothChanges.block(next.state(),false).state().equals(stairs),"Stair state round-trip preserves facing/half/shape/water");
        var slab=Blocks.CUT_COPPER_SLAB.defaultBlockState().setValue(SlabBlock.TYPE,SlabType.TOP).setValue(SlabBlock.WATERLOGGED,true);
        h.assertTrue(TimeClothChanges.block(TimeClothChanges.block(slab,true).state(),false).state().equals(slab),"Slab state preserved");
        h.assertTrue(!TimeClothChanges.block(Blocks.WAXED_COPPER_BLOCK.defaultBlockState(),true).ready(),"Wax protected");
        var p=player(h);block(h,p,Blocks.COPPER_BLOCK.defaultBlockState(),true);h.assertTrue(p.getMainHandItem().getDamageValue()==2,"Copper costs two");h.succeed();
    }
    @GameTest(template="door_arena",batch="timecloth") public static void containersAndDoublePlantsCannotBeTimeChanged(GameTestHelper h) {
        for(Block block:new Block[]{Blocks.CHEST,Blocks.BARREL,Blocks.FURNACE,Blocks.SUNFLOWER,Blocks.TALL_GRASS})
            h.assertTrue(!TimeClothChanges.block(block.defaultBlockState(),true).ready(),"Unsafe block rejected "+block);
        h.succeed();
    }
    @GameTest(template="door_arena",batch="timecloth") public static void ageRoundTripKeepsUuidHealthDataAndBreedingWait(GameTestHelper h) {
        var cow=animal(h,EntityType.COW);cow.setAge(6000);cow.setHealth(7);cow.setCustomName(net.minecraft.network.chat.Component.literal("Keep"));
        cow.getPersistentData().putString("other_mod:keep","payload");var uuid=cow.getUUID();
        h.assertTrue(TimeClothChanges.animal(cow,false)==TimeClothChanges.Reason.READY,"Adult supported");
        TimeClothChanges.age(cow,false);h.assertTrue(cow.isBaby(),"Becomes baby");
        var saved=new net.minecraft.nbt.CompoundTag();cow.saveWithoutId(saved);var reload=EntityType.COW.create(h.getLevel());reload.load(saved);
        TimeClothChanges.age(reload,true);
        h.assertTrue(reload.getAge()==6000 && reload.getUUID().equals(uuid) && reload.getHealth()==7 && "payload".equals(reload.getPersistentData().getString("other_mod:keep")),"Save/load age toggle preserves original identity, health, data and breeding cooldown");h.succeed();
    }
    @GameTest(template="door_arena",batch="timecloth") public static void tamedPetAndMomotaroRelationshipsSurviveAgeChange(GameTestHelper h) {
        var p=player(h);var wolf=animal(h,EntityType.WOLF);wolf.tame(p);
        dev.xiaoye.doraemon.momotaro.MomotaroState.tame(wolf,p);
        dev.xiaoye.doraemon.momotaro.MomotaroState.setFollowing(wolf,true);
        wolf.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.FIRE_RESISTANCE,200));
        TimeClothChanges.age(wolf,false);TimeClothChanges.age(wolf,true);
        h.assertTrue(wolf.getOwnerUUID().equals(p.getUUID()) && dev.xiaoye.doraemon.momotaro.MomotaroState.isOwner(wolf,p)
                && dev.xiaoye.doraemon.momotaro.MomotaroState.isFollowing(wolf) && wolf.hasEffect(net.minecraft.world.effect.MobEffects.FIRE_RESISTANCE),"Pet ownership, Momotaro follow and effects retained");h.succeed();
    }
    @GameTest(template="door_arena",batch="timecloth") public static void animalInteractionCostsEightAndOtherOwnerIsProtected(GameTestHelper h) {
        var p=player(h);var cow=animal(h,EntityType.COW);
        h.assertTrue(GadgetRegistry.TIME_CLOTH.get().interactLivingEntity(p.getMainHandItem(),p,cow,InteractionHand.MAIN_HAND)==InteractionResult.CONSUME,"Animal click succeeds");
        h.assertTrue(cow.isBaby() && p.getMainHandItem().getDamageValue()==8,"One age change, one eight-point charge");
        p.getCooldowns().removeCooldown(GadgetRegistry.TIME_CLOTH.get());var wolf=animal(h,EntityType.WOLF);wolf.setOwnerUUID(UUID.randomUUID());wolf.setTame(true);
        h.assertTrue(GadgetRegistry.TIME_CLOTH.get().interactLivingEntity(p.getMainHandItem(),p,wolf,InteractionHand.MAIN_HAND)==InteractionResult.FAIL && !wolf.isBaby(),"Other player's pet protected");h.succeed();
    }
    @GameTest(template="door_arena",batch="timecloth") public static void ridingAndBlockedGrowthAreSafelyRejected(GameTestHelper h) {
        var p=player(h);var cow=animal(h,EntityType.COW);p.startRiding(cow,true);
        h.assertTrue(TimeClothChanges.animal(cow,false)==TimeClothChanges.Reason.BLOCKED,"Passengers prevent size change");p.stopRiding();
        cow.setAge(-24000);var pos=cow.blockPosition();h.getLevel().setBlockAndUpdate(pos.above(),Blocks.STONE.defaultBlockState());
        h.assertTrue(TimeClothChanges.animal(cow,true)==TimeClothChanges.Reason.BLOCKED,"Cannot grow into a low ceiling");h.succeed();
    }
    @GameTest(template="door_arena",batch="timecloth") public static void permissionVetoBlocksWorldMutation(GameTestHelper h) {
        var p=player(h);java.util.function.Consumer<CompatAccessEvent> veto=e->{if(e.getPlayer()==p && e.getAction()==CompatAccessEvent.Action.TIME_CHANGE)e.setCanceled(true);};
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(net.minecraftforge.eventbus.api.EventPriority.HIGHEST,false,CompatAccessEvent.class,veto);
        try {block(h,p,Blocks.COPPER_BLOCK.defaultBlockState(),true);h.assertTrue(p.getMainHandItem().getDamageValue()==0,"Protection veto consumes nothing");}
        finally {net.minecraftforge.common.MinecraftForge.EVENT_BUS.unregister(veto);}h.succeed();
    }
    @GameTest(template="door_arena",batch="timecloth") public static void recipeIsExactAndOptionalEnergyToolsAreRejected(GameTestHelper h) {
        var recipe=h.getLevel().getRecipeManager().byKey(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(DoraemonGadgets.MOD_ID,"time_cloth")).orElseThrow();
        h.assertTrue(recipe.getResultItem(h.getLevel().registryAccess()).is(GadgetRegistry.TIME_CLOTH.get()),"Live recipe outputs one cloth");
        var ingredients=recipe.getIngredients();h.assertTrue(ingredients.size()==9 && ingredients.get(4).test(new ItemStack(GadgetRegistry.FUTURE_TECHNOLOGY_CORE.get()))
                && ingredients.get(1).test(new ItemStack(Items.CLOCK)) && ingredients.get(7).test(new ItemStack(Items.STRING)),"Clock/core/string positions correct");
        if(net.minecraftforge.fml.ModList.get().isLoaded("mekanism")) {
            var item=net.minecraftforge.registries.ForgeRegistries.ITEMS.getValue(net.minecraft.resources.ResourceLocation.parse("mekanism:configurator"));
            h.assertTrue(item!=null && !TimeClothChanges.item(new ItemStack(item),false).ready(),"Mekanism's independent energy tool is not assumed repairable");
        }
        h.succeed();
    }
    @GameTest(template="door_arena",batch="timecloth") public static void helmetAndInstalledBagKeepIndependentContentsAndWear(GameTestHelper h) {
        var p=player(h);var helmet=new ItemStack(Items.IRON_HELMET);helmet.setDamageValue(100);
        var copter=new ItemStack(GadgetRegistry.TAKE_COPTER.get());copter.setDamageValue(311);
        dev.xiaoye.doraemon.equipment.HeadAttachments.install(helmet,copter);
        var attachments=helmet.getTag().getCompound(dev.xiaoye.doraemon.equipment.HeadAttachments.KEY).copy();
        var m=menu(h,p,helmet);h.assertTrue(m.clickMenuButton(p,m.revision()),"Combined helmet repairs");
        h.assertTrue(helmet.getDamageValue()==58 && attachments.equals(helmet.getTag().getCompound(dev.xiaoye.doraemon.equipment.HeadAttachments.KEY)),"Only helmet damage changes");m.removed(p);
        var bag=new ItemStack(GadgetRegistry.BAG.get());var id=dev.xiaoye.doraemon.bag.BagData.ensureId(bag);
        var storage=net.minecraft.core.NonNullList.withSize(108,ItemStack.EMPTY);storage.set(7,new ItemStack(Items.DIAMOND,13));
        dev.xiaoye.doraemon.bag.BagData.writeStorage(bag,storage);
        var chest=new ItemStack(Items.IRON_CHESTPLATE);chest.setDamageValue(100);dev.xiaoye.doraemon.bag.BagData.install(chest,bag);
        var original=chest.getTag().getCompound(dev.xiaoye.doraemon.bag.BagData.INSTALLED_KEY).copy();m=menu(h,p,chest);
        h.assertTrue(m.clickMenuButton(p,m.revision()),"Installed-bag chestplate repairs");
        h.assertTrue(chest.getDamageValue()==40 && original.equals(chest.getTag().getCompound(dev.xiaoye.doraemon.bag.BagData.INSTALLED_KEY))
                && id.equals(dev.xiaoye.doraemon.bag.BagData.installedId(chest)),"Bag UUID, contents and bindings remain intact");m.removed(p);h.succeed();
    }
    @GameTest(template="door_arena",batch="timecloth") public static void outfitDiscountAndLastUseReturnToolSafely(GameTestHelper h) {
        var p=player(h);p.setItemSlot(EquipmentSlot.HEAD,new ItemStack(GadgetRegistry.DORAEMON_HOOD.get()));p.setItemSlot(EquipmentSlot.CHEST,new ItemStack(GadgetRegistry.DORAEMON_CHESTPLATE.get()));
        p.setItemSlot(EquipmentSlot.LEGS,new ItemStack(GadgetRegistry.DORAEMON_LEGGINGS.get()));p.setItemSlot(EquipmentSlot.FEET,new ItemStack(GadgetRegistry.DORAEMON_BOOTS.get()));
        p.getMainHandItem().setDamageValue(252);var m=menu(h,p,tool(150));
        h.assertTrue(m.clickMenuButton(p,m.revision()),"Four remaining durability pays discounted eight-point action");
        h.assertTrue(p.getInventory().countItem(GadgetRegistry.TIME_CLOTH.get())==0 && p.getInventory().countItem(Items.IRON_PICKAXE)==1,"Last use breaks only cloth and returns processed tool");h.succeed();
    }
    @GameTest(template="door_arena",batch="timecloth") public static void naturalGrowthCannotClearStoredBreedingWait(GameTestHelper h) {
        var cow=animal(h,EntityType.COW);cow.setAge(6000);TimeClothChanges.age(cow,false);
        cow.tick();cow.tick();
        int remaining=cow.getPersistentData().getInt(TimeClothChanges.BREEDING);
        h.assertTrue(remaining==5998,"Stored wait advances only with actual entity ticks");
        cow.setAge(0);
        h.assertTrue(cow.getAge()==5998 && !cow.getPersistentData().contains(TimeClothChanges.BREEDING),"Feeding or forced standard growth restores remaining wait instead of zero");h.succeed();
    }
    @GameTest(template="door_arena",batch="timecloth") public static void repeatedCropChangesMakeNoDropsOrExtraStacks(GameTestHelper h) {
        var p=player(h);var pos=h.absolutePos(new BlockPos(8,2,8));var box=new AABB(pos).inflate(3);
        h.getLevel().setBlockAndUpdate(pos.below(),Blocks.FARMLAND.defaultBlockState());h.getLevel().setBlockAndUpdate(pos,Blocks.WHEAT.defaultBlockState());
        int before=h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,box).size();
        for(int i=0;i<40;i++) {
            TimeClothItem.setForward(p.getMainHandItem(),i%2==0);p.getCooldowns().removeCooldown(GadgetRegistry.TIME_CLOTH.get());
            var result=GadgetRegistry.TIME_CLOTH.get().useOn(new UseOnContext(p,InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(pos),Direction.UP,pos,false)));
            h.assertTrue(result==InteractionResult.CONSUME,"Each legal one-stage change succeeds");
        }
        h.assertTrue(h.getLevel().getBlockState(pos).equals(Blocks.WHEAT.defaultBlockState()) && h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,box).size()==before,"Repeated changes produce no seeds, harvests or drops");
        h.assertTrue(p.getMainHandItem().getDamageValue()==40 && p.getInventory().countItem(GadgetRegistry.TIME_CLOTH.get())==1,"Exactly forty use costs, one cloth");h.succeed();
    }
    @GameTest(template="door_arena",batch="timecloth") public static void twoPlayersCannotRepeatSameAnimalTransition(GameTestHelper h) {
        var a=player(h);var b=player(h);var cow=animal(h,EntityType.COW);var id=cow.getUUID();
        GadgetRegistry.TIME_CLOTH.get().interactLivingEntity(a.getMainHandItem(),a,cow,InteractionHand.MAIN_HAND);
        var result=GadgetRegistry.TIME_CLOTH.get().interactLivingEntity(b.getMainHandItem(),b,cow,InteractionHand.MAIN_HAND);
        h.assertTrue(result==InteractionResult.FAIL && b.getMainHandItem().getDamageValue()==0 && cow.isBaby() && cow.getUUID().equals(id),"Second red request sees current baby state and creates nothing");
        var m=menu(h,a,tool(100));h.assertTrue(!m.clickMenuButton(b,m.revision()),"Another player cannot operate someone else's menu");m.removed(a);h.succeed();
    }
    @GameTest(template="door_arena",batch="timecloth") public static void foreignDurabilityItemKeepsForgeCapabilityInventory(GameTestHelper h) {
        var p=player(h);var target=new ItemStack(CompatTestContent.CAP_HEAD.get());target.setDamageValue(160);
        var storage=target.getCapability(net.minecraftforge.common.capabilities.ForgeCapabilities.ITEM_HANDLER).orElseThrow(()->new IllegalStateException("Missing capability"));
        storage.insertItem(0,new ItemStack(Items.DIAMOND,5),false);
        var m=menu(h,p,target);h.assertTrue(m.clickMenuButton(p,m.revision()),"Foreign standard-durability equipment is supported");
        h.assertTrue(target.getDamageValue()==85 && storage.getStackInSlot(0).is(Items.DIAMOND) && storage.getStackInSlot(0).getCount()==5,"Only wear changes, attached capability inventory retained");
        m.removed(p);h.succeed();
    }
    @GameTest(template="door_arena",batch="timecloth") public static void specificPetInteractionPreemptsSitAndSneakDoesNotFlip(GameTestHelper h) {
        var p=player(h);var wolf=animal(h,EntityType.WOLF);wolf.tame(p);wolf.setOrderedToSit(false);
        var event=new net.minecraftforge.event.entity.player.PlayerInteractEvent.EntityInteractSpecific(p,InteractionHand.MAIN_HAND,wolf,Vec3.ZERO);
        h.assertTrue(net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(event) && wolf.isBaby() && !wolf.isOrderedToSit(),"Cloth interaction runs before ordinary pet sitting");
        p.getCooldowns().removeCooldown(GadgetRegistry.TIME_CLOTH.get());p.setShiftKeyDown(true);
        var before=p.getMainHandItem().copy();event=new net.minecraftforge.event.entity.player.PlayerInteractEvent.EntityInteractSpecific(p,InteractionHand.MAIN_HAND,wolf,Vec3.ZERO);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(event);
        h.assertTrue(ItemStack.matches(before,p.getMainHandItem()),"Sneak on an animal neither flips nor charges cloth");h.succeed();
    }
    @GameTest(template="door_arena",batch="timecloth") public static void growthLootAndCustomEvolutionCallbacksAreNotRun(GameTestHelper h) {
        var turtle=animal(h,EntityType.TURTLE);turtle.setAge(-24000);
        h.assertTrue(TimeClothChanges.animal(turtle,true)==TimeClothChanges.Reason.UNSUPPORTED,"Turtle growth loot cannot be farmed with repeated time changes");
        var foreign=new Cow(EntityType.COW,h.getLevel()) {
            @Override protected void ageBoundaryReached() { throw new IllegalStateException("Custom evolution must not execute"); }
        };
        h.assertTrue(TimeClothChanges.animal(foreign,false)==TimeClothChanges.Reason.UNSUPPORTED,"Custom growth callbacks require a dedicated safe adapter");h.succeed();
    }
    @GameTest(template="door_arena",batch="timecloth") public static void nativeBlockClickDoesNotOpenOrChangeContainer(GameTestHelper h) {
        var p=player(h);var pos=h.absolutePos(new BlockPos(8,2,8));
        h.getLevel().setBlockAndUpdate(pos,Blocks.CHEST.defaultBlockState());
        var chest=(net.minecraft.world.level.block.entity.ChestBlockEntity)h.getLevel().getBlockEntity(pos);
        chest.setItem(0,new ItemStack(Items.DIAMOND,7));
        var hit=new BlockHitResult(Vec3.atCenterOf(pos),Direction.UP,pos,false);
        var result=p.gameMode.useItemOn(p,h.getLevel(),p.getMainHandItem(),InteractionHand.MAIN_HAND,hit);
        h.assertTrue(result==InteractionResult.FAIL && p.containerMenu==p.inventoryMenu,"Cloth reports unsupported target before chest GUI consumes the click");
        h.assertTrue(chest.getItem(0).getCount()==7 && p.getMainHandItem().getDamageValue()==0,"Container and cloth unchanged");
        var event=new net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock(p,InteractionHand.MAIN_HAND,pos,hit);
        event.setUseItem(net.minecraftforge.eventbus.api.Event.Result.DENY);TimeClothEvents.block(event);
        h.assertTrue(event.getUseItem()==net.minecraftforge.eventbus.api.Event.Result.DENY,"An earlier item protection veto is retained");h.succeed();
    }
    @GameTest(template="door_arena",batch="timecloth") public static void unsupportedInputExplainsRefusalAndReturnsSafely(GameTestHelper h) {
        var p=player(h);var target=new ItemStack(Items.DIAMOND);p.getInventory().setItem(9,target);
        var m=menu(h,p,ItemStack.EMPTY);m.quickMoveStack(p,1);m.broadcastChanges();
        h.assertTrue(m.target().is(Items.DIAMOND) && m.preview().reason()==TimeClothChanges.Reason.UNSUPPORTED,"Unsupported input remains visible with a reason");
        h.assertTrue(!m.clickMenuButton(p,m.revision()) && p.getMainHandItem().getDamageValue()==0,"Unsupported preview cannot execute");
        m.removed(p);h.assertTrue(p.getInventory().countItem(Items.DIAMOND)==1,"One original item returned");h.succeed();
    }
    @GameTest(template="door_arena",batch="timecloth") public static void offhandClothLocksItsSourceAndRetainsModeThroughDrop(GameTestHelper h) {
        var p=player(h);var source=cloth();TimeClothItem.setForward(source,true);source.setDamageValue(17);
        p.setItemInHand(InteractionHand.OFF_HAND,source);var m=new TimeClothMenu(38,p.getInventory(),40);p.containerMenu=m;
        m.slots.get(0).set(tool(100));m.broadcastChanges();m.clicked(0,40,ClickType.SWAP,p);
        h.assertTrue(p.getOffhandItem()==source && m.forward() && m.target().getDamageValue()==100,"Offhand swap cannot replace the session source");
        h.assertTrue(m.clickMenuButton(p,m.revision()) && source.getDamageValue()==25 && m.target().getDamageValue()==163,"Offhand blue session processes one tool");
        m.removed(p);p.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);
        var drop=p.drop(source,false);var saved=new net.minecraft.nbt.CompoundTag();drop.saveWithoutId(saved);
        var loaded=EntityType.ITEM.create(h.getLevel());loaded.load(saved);var picked=loaded.getItem();p.getInventory().add(picked);
        h.assertTrue(TimeClothItem.forward(source) && source.getDamageValue()==25 && p.getInventory().items.stream().anyMatch(s->s.is(GadgetRegistry.TIME_CLOTH.get()) && TimeClothItem.forward(s) && s.getDamageValue()==25),"Dropped stack save/load and inventory pickup retain blue mode and wear");h.succeed();
    }
    @GameTest(template="door_arena",batch="timecloth") public static void disconnectedMenuReturnsInputBeforePlayerSave(GameTestHelper h) {
        var p=player(h,false);var target=tool(97);target.getOrCreateTag().putString("other_mod:keep","original");
        var m=menu(h,p,target);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent(p));
        h.assertTrue(p.containerMenu==p.inventoryMenu,"Logout closes transient input before PlayerList saves inventory");m.removed(p);
        var saved=new net.minecraft.nbt.CompoundTag();p.saveWithoutId(saved);
        var reloaded=player(h);reloaded.getInventory().clearContent();reloaded.getInventory().load(saved.getList("Inventory",10));
        var kept=reloaded.getInventory().items.stream().filter(s->s.is(Items.IRON_PICKAXE)).toList();
        h.assertTrue(kept.size()==1 && kept.get(0).getDamageValue()==97 && "original".equals(kept.get(0).getTag().getString("other_mod:keep")),"Disconnected input is returned exactly once before inventory save/load");h.succeed();
    }
}
