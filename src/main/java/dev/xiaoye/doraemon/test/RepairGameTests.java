package dev.xiaoye.doraemon.test;

import com.mojang.authlib.GameProfile;
import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.bag.*;
import dev.xiaoye.doraemon.registry.GadgetRegistry;
import dev.xiaoye.doraemon.retrieval.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import java.util.UUID;

@GameTestHolder(DoraemonGadgets.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RepairGameTests {
    private static ServerPlayer player(GameTestHelper h, BlockPos pos) {
        ServerPlayer player = new ServerPlayer(h.getLevel().getServer(), h.getLevel(),
                new GameProfile(UUID.randomUUID(), "audit-player")) {
            @Override public void displayClientMessage(Component message, boolean actionBar) {}
        };
        player.connection = new net.minecraft.server.network.ServerGamePacketListenerImpl(h.getLevel().getServer(),
                new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND) {
                    @Override public void send(net.minecraft.network.protocol.Packet<?> packet) {}
                }, player);
        player.setPos(pos.getX() + .5, pos.getY() + 1, pos.getZ() + .5);
        return player;
    }

    @GameTest(template = "empty")
    public static void closingStaleBagMenuNeverRestoresWithdrawnStack(GameTestHelper h) {
        Player player = h.makeMockPlayer();
        ItemStack bag = new ItemStack(GadgetRegistry.BAG.get());
        UUID id = BagData.ensureId(bag);
        player.getInventory().items.set(20, bag);
        NonNullList<ItemStack> contents = NonNullList.withSize(108, ItemStack.EMPTY);
        NonNullList<ItemStack> bindings = NonNullList.withSize(9, ItemStack.EMPTY);
        contents.set(0, new ItemStack(Items.DIAMOND));
        bindings.set(0, new ItemStack(Items.DIAMOND));
        BagData.writeStorage(bag, contents);
        BagData.writeBindings(bag, bindings);
        BagState.opened(player.getUUID(), id);
        BagMenu menu = new BagMenu(1, player.getInventory(), id, "audit", BagHandle.open(player, id));
        player.containerMenu = player.inventoryMenu;
        BagQuickSlots.use(player, 1);
        h.assertTrue(player.getMainHandItem().is(Items.DIAMOND), "Quick slot did not take diamond");
        menu.removed(player);
        contents.clear();
        BagData.readStorage(bag, contents);
        int total = player.getMainHandItem().getCount();
        for (ItemStack item : contents) if (item.is(Items.DIAMOND)) total += item.getCount();
        h.assertTrue(total == 1, "Closing an older menu must conserve one diamond, observed " + total);
        BagState.forget(player.getUUID());
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void lockedChestCannotBeBoundOrAccessedAfterLockChanges(GameTestHelper h) {
        BlockPos pos = h.absolutePos(new BlockPos(1, 1, 1));
        h.getLevel().setBlockAndUpdate(pos, Blocks.CHEST.defaultBlockState());
        ChestBlockEntity chest = (ChestBlockEntity) h.getLevel().getBlockEntity(pos);
        CompoundTag tag = chest.saveWithoutMetadata();
        tag.putString("Lock", "audit-secret");
        chest.load(tag);
        chest.setItem(0, new ItemStack(Items.DIAMOND));
        ServerPlayer player = player(h, pos);
        ItemStack bag = new ItemStack(GadgetRegistry.RETRIEVAL_BAG.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, bag);
        UUID id = RetrievalBagItem.ensureId(bag);
        h.assertTrue(!chest.canOpen(player), "Vanilla chest was not locked");
        h.assertTrue(!RetrievalContainers.bind(player, id, pos, "audit"), "Locked chest binding must be denied");
        tag.putString("Lock", ""); chest.load(tag);
        chest.setItem(0, new ItemStack(Items.DIAMOND));
        h.assertTrue(RetrievalContainers.bind(player, id, pos, "audit"), "Unlocked chest binding must succeed");
        try (var access = new RetrievalContainers.Access(player, RetrievalBagData.get(player.server).bag(id).containers)) {
            h.assertTrue(access.valid() && access.slot(0) != null, "Unlocked source must be accessible");
            tag = chest.saveWithoutMetadata(); tag.putString("Lock", "audit-secret"); chest.load(tag);
            h.assertTrue(!access.valid(), "A lock added after opening must invalidate access");
        }
        try (var access = new RetrievalContainers.Access(player, RetrievalBagData.get(player.server).bag(id).containers)) {
            h.assertTrue(access.slot(0) == null && chest.getItem(0).is(Items.DIAMOND), "Reopening must not expose locked contents");
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void doubleSlabRetrievalConservesBothItems(GameTestHelper h) {
        BlockPos pos = h.absolutePos(new BlockPos(1, 1, 1));
        h.getLevel().setBlockAndUpdate(pos, Blocks.OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.DOUBLE));
        ServerPlayer player = player(h, pos);
        var area = new RetrievalBagData.AreaBinding(UUID.randomUUID(), "audit", h.getLevel().dimension().location(), pos, pos);
        int moved = RetrievalAreas.retrieveBlocks(player, area, ResourceLocation.fromNamespaceAndPath("minecraft", "oak_slab"), 1);
        int count = 0;
        for (ItemStack item : player.getInventory().items) if (item.is(Items.OAK_SLAB)) count += item.getCount();
        h.assertTrue(moved == 2 && count == 2 && h.getLevel().getBlockState(pos).isAir(),
                "Both slab items must survive retrieval, moved=" + moved + ", count=" + count);
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void tunnelExitUsesTheActualRotatedPlayerBody(GameTestHelper h) {
        Player player = h.makeMockPlayer();
        BlockPos center = h.absolutePos(new BlockPos(2, 3, 2));
        dev.xiaoye.doraemon.gravitypaint.GravityManager.state(player).lock(
                dev.xiaoye.doraemon.gravitypaint.PaintSurface.of(center, net.minecraft.core.Direction.EAST));
        player.setPos(center.getX(), center.getY(), center.getZ());
        var end = new dev.xiaoye.doraemon.throughring.TunnelEnd(
                net.minecraft.world.phys.Vec3.atCenterOf(center), net.minecraft.core.Direction.SOUTH);
        var expected = dev.xiaoye.doraemon.throughring.TunnelSafety.exitPosition(end, player.getBoundingBox(),
                net.minecraft.world.phys.Vec3.ZERO);
        BlockPos obstacle = BlockPos.containing(expected.add(1.7, 0, 0));
        h.getLevel().setBlockAndUpdate(obstacle, Blocks.STONE.defaultBlockState());
        var target = dev.xiaoye.doraemon.throughring.TunnelSafety.safeExit(h.getLevel(), player, end, player.getBoundingBox());
        try {
            if (target != null) {
                player.setPos(target);
                h.assertTrue(h.getLevel().noCollision(player, player.getBoundingBox()), "An accepted exit must fit the actual rotated body");
            }
            h.succeed();
        } finally {
            dev.xiaoye.doraemon.gravitypaint.GravityManager.forget(player);
            h.getLevel().setBlockAndUpdate(obstacle, Blocks.AIR.defaultBlockState());
        }
    }

    @GameTest(template = "empty", timeoutTicks = 50)
    public static void lightSoundWaitsForItsRealTickDeadline(GameTestHelper h) {
        var level = h.getLevel(); var location = net.minecraft.world.phys.Vec3.atCenterOf(h.absolutePos(new BlockPos(2,2,2)));
        long deadline = level.getGameTime() + 20; long[] played = {-1};
        java.util.function.Consumer<net.minecraftforge.event.PlayLevelSoundEvent.AtPosition> listener = event -> {
            if (event.getLevel() == level && event.getPosition().equals(location)) played[0] = level.getGameTime();
        };
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(listener);
        dev.xiaoye.doraemon.sound.DelayedSounds.schedule(level, 20, location.x, location.y, location.z,
                net.minecraft.sounds.SoundEvents.NOTE_BLOCK_CHIME.value(), 1, 1);
        h.runAfterDelay(2, () -> {
            if (played[0] != -1) {
                net.minecraftforge.common.MinecraftForge.EVENT_BUS.unregister(listener);
                h.fail("Sound played before its deadline");
            }
        });
        h.runAfterDelay(23, () -> {
            try { h.assertTrue(played[0] >= deadline && played[0] <= deadline + 1, "Sound must play at its deadline, actual=" + played[0]); h.succeed(); }
            finally { net.minecraftforge.common.MinecraftForge.EVENT_BUS.unregister(listener); }
        });
    }

    @GameTest(template = "empty")
    public static void bagQuickPacketIsRejectedWhileMenuIsOpen(GameTestHelper h) {
        Player player = h.makeMockPlayer(); ItemStack bag = new ItemStack(GadgetRegistry.BAG.get()); UUID id = BagData.ensureId(bag);
        var storage = NonNullList.withSize(108, ItemStack.EMPTY); var bindings = NonNullList.withSize(9, ItemStack.EMPTY);
        storage.set(0, new ItemStack(Items.DIAMOND)); bindings.set(0, new ItemStack(Items.DIAMOND));
        BagData.writeStorage(bag, storage); BagData.writeBindings(bag, bindings); player.getInventory().items.set(20, bag);
        BagState.opened(player.getUUID(), id); BagMenu menu = new BagMenu(1, player.getInventory(), id, "test", BagHandle.open(player, id)); player.containerMenu = menu;
        try {
            BagQuickSlots.use(player, 1); h.assertTrue(player.getMainHandItem().isEmpty(), "GUI-open quick request must be rejected");
            h.assertTrue(menu.getSlot(0).getItem().is(Items.DIAMOND), "The source must remain unchanged"); h.succeed();
        } finally { menu.removed(player); BagState.forget(player.getUUID()); }
    }

    @GameTest(template = "empty")
    public static void fullBagSwapUsesTheFreedSlot(GameTestHelper h) {
        Player player = h.makeMockPlayer(); ItemStack bag = new ItemStack(GadgetRegistry.BAG.get()); UUID id = BagData.ensureId(bag);
        var storage = NonNullList.withSize(108, ItemStack.EMPTY); var bindings = NonNullList.withSize(9, ItemStack.EMPTY);
        for (int i=0;i<108;i++) storage.set(i,new ItemStack(Items.STONE,64));
        storage.set(0,new ItemStack(Items.DIAMOND,32)); bindings.set(0,new ItemStack(Items.DIAMOND));
        BagData.writeStorage(bag,storage); BagData.writeBindings(bag,bindings); player.getInventory().items.set(20,bag);
        player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.DIRT,64)); BagState.opened(player.getUUID(),id);
        try {
            BagQuickSlots.use(player,1); BagData.readStorage(bag,storage);
            h.assertTrue(player.getMainHandItem().is(Items.DIAMOND) && player.getMainHandItem().getCount()==32,"A full bag must allow the whole-stack swap");
            h.assertTrue(storage.get(0).is(Items.DIRT) && storage.get(0).getCount()==64,"The old held stack must fill the freed slot"); h.succeed();
        } finally { BagState.forget(player.getUUID()); }
    }

    @GameTest(template = "empty")
    public static void doubleSlabNeedsRoomForBothItems(GameTestHelper h) {
        BlockPos pos=h.absolutePos(new BlockPos(1,1,1)); var original=Blocks.OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE,SlabType.DOUBLE);
        h.getLevel().setBlockAndUpdate(pos,original); ServerPlayer player=player(h,pos);
        for(int i=0;i<36;i++) player.getInventory().items.set(i,new ItemStack(Items.STONE,64));
        player.getInventory().items.set(0,new ItemStack(Items.OAK_SLAB,63));
        var area=new RetrievalBagData.AreaBinding(UUID.randomUUID(),"test",h.getLevel().dimension().location(),pos,pos);
        h.assertTrue(RetrievalAreas.retrieveBlocks(player,area,ResourceLocation.fromNamespaceAndPath("minecraft","oak_slab"),1)==0,"A double slab cannot fit into one free item space");
        h.assertTrue(h.getLevel().getBlockState(pos).equals(original) && player.getMainHandItem().getCount()==63,"A rejected move must preserve the world and inventory"); h.succeed();
    }

    @GameTest(template = "empty")
    public static void cancelledAreaBreakLeavesWorldAndInventoryUnchanged(GameTestHelper h) {
        BlockPos pos=h.absolutePos(new BlockPos(1,1,1)); h.getLevel().setBlockAndUpdate(pos,Blocks.DIAMOND_BLOCK.defaultBlockState());
        ServerPlayer player=player(h,pos); var area=new RetrievalBagData.AreaBinding(UUID.randomUUID(),"test",h.getLevel().dimension().location(),pos,pos);
        java.util.function.Consumer<net.minecraftforge.event.level.BlockEvent.BreakEvent> listener=event->{ if(event.getPos().equals(pos))event.setCanceled(true); };
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(listener);
        try {
            int moved=RetrievalAreas.retrieveBlocks(player,area,ResourceLocation.fromNamespaceAndPath("minecraft","diamond_block"),1);
            h.assertTrue(moved==0 && h.getLevel().getBlockState(pos).is(Blocks.DIAMOND_BLOCK),"Cancelled break must preserve the source");
            h.assertTrue(player.getInventory().isEmpty(),"Cancelled break must create no item"); h.succeed();
        } finally { net.minecraftforge.common.MinecraftForge.EVENT_BUS.unregister(listener); }
    }

    @GameTest(template = "empty")
    public static void cancelledFluidPlacementRollsBackDestinationAndKeepsSource(GameTestHelper h) {
        BlockPos source=h.absolutePos(new BlockPos(1,1,1)), target=h.absolutePos(new BlockPos(3,1,3));
        h.getLevel().setBlockAndUpdate(source,Blocks.WATER.defaultBlockState()); h.getLevel().setBlockAndUpdate(target,Blocks.AIR.defaultBlockState());
        ServerPlayer player=player(h,target); var area=new RetrievalBagData.AreaBinding(UUID.randomUUID(),"test",h.getLevel().dimension().location(),source,source);
        java.util.function.Consumer<net.minecraftforge.event.level.BlockEvent.EntityPlaceEvent> listener=event->{ if(event.getPos().equals(target))event.setCanceled(true); };
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(listener);
        try {
            h.assertTrue(!RetrievalAreas.moveFluid(player,area,"minecraft:water",target,net.minecraft.core.Direction.UP),"Cancelled placement must fail");
            h.assertTrue(h.getLevel().getFluidState(source).isSource() && h.getLevel().getBlockState(target).isAir(),"Cancellation must preserve the source and restore destination");h.succeed();
        } finally { net.minecraftforge.common.MinecraftForge.EVENT_BUS.unregister(listener); }
    }

    @GameTest(template = "empty")
    public static void remoteMenuKeepsOnlyCurrentPageSourcesActive(GameTestHelper h) {
        ServerPlayer player=player(h,h.absolutePos(new BlockPos(2,1,2))); ItemStack bag=new ItemStack(GadgetRegistry.RETRIEVAL_BAG.get());
        player.setItemInHand(InteractionHand.MAIN_HAND,bag); UUID id=RetrievalBagItem.ensureId(bag);
        for(int i=0;i<6;i++) {
            BlockPos pos=h.absolutePos(new BlockPos((i%3)*2,1,(i/3)*2)); h.getLevel().setBlockAndUpdate(pos,Blocks.CHEST.defaultBlockState());
            h.assertTrue(RetrievalContainers.bind(player,id,pos,"chest"+i),"Chest binding must succeed");
        }
        try(var access=new RetrievalContainers.Access(player,RetrievalBagData.get(player.server).bag(id).containers)) {
            h.assertTrue(access.size()==162 && access.activeContainers()==2,"Only two 27-slot sources belong to the first page");
            h.assertTrue(access.activatePage(2) && access.activeContainers()==2 && access.slot(0)==null && access.slot(108)!=null,"Paging must release the previous sources");h.succeed();
        }
    }

    @GameTest(template = "empty")
    public static void furnaceRemoteResultFiresSmeltingCallbackAndClearsRecipes(GameTestHelper h) {
        BlockPos pos=h.absolutePos(new BlockPos(1,1,1));h.getLevel().setBlockAndUpdate(pos,Blocks.FURNACE.defaultBlockState());
        var furnace=(net.minecraft.world.level.block.entity.FurnaceBlockEntity)h.getLevel().getBlockEntity(pos);
        furnace.setItem(2,new ItemStack(Items.IRON_INGOT,3));
        var recipe=h.getLevel().getRecipeManager().byKey(ResourceLocation.fromNamespaceAndPath("minecraft","iron_ingot_from_smelting_raw_iron")).orElseThrow();
        furnace.setRecipeUsed(recipe); ServerPlayer player=player(h,pos); ItemStack bag=new ItemStack(GadgetRegistry.RETRIEVAL_BAG.get());
        player.setItemInHand(InteractionHand.MAIN_HAND,bag); UUID id=RetrievalBagItem.ensureId(bag);h.assertTrue(RetrievalContainers.bind(player,id,pos,"furnace"),"Furnace binding failed");
        int[] crafted={0};java.util.function.Consumer<net.minecraftforge.event.entity.player.PlayerEvent.ItemSmeltedEvent> listener=event->{if(event.getEntity()==player)crafted[0]+=event.getSmelting().getCount();};
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(listener);
        var menu=new RetrievalBagMenu(1,player.getInventory(),id);
        try {
            h.assertTrue(!menu.getSlot(0).mayPlace(new ItemStack(Items.IRON_INGOT)) && !menu.getSlot(1).mayPlace(new ItemStack(Items.COAL)), "Remote output and fuel restrictions must match their real slot indices");
            menu.clicked(0,1,ClickType.PICKUP,player);
            h.assertTrue(menu.getCarried().getCount()==2 && furnace.getItem(2).getCount()==1 && crafted[0]==2,"Right-click extraction must fire the native callback for the actual amount: cursor="+menu.getCarried()+", output="+furnace.getItem(2)+", callback="+crafted[0]);
            h.assertTrue(furnace.saveWithoutMetadata().getCompound("RecipesUsed").isEmpty(),"Smelting experience bookkeeping must be consumed once");h.succeed();
        } finally {menu.removed(player);net.minecraftforge.common.MinecraftForge.EVENT_BUS.unregister(listener);}
    }

    @GameTest(template = "empty")
    public static void otherPlayersPetsCannotBeCaptured(GameTestHelper h) {
        BlockPos pos=h.absolutePos(new BlockPos(2,1,2));ServerPlayer player=player(h,pos);ItemStack bag=new ItemStack(GadgetRegistry.RETRIEVAL_BAG.get());
        player.setItemInHand(InteractionHand.MAIN_HAND,bag);UUID id=RetrievalBagItem.ensureId(bag);
        var wolf=net.minecraft.world.entity.EntityType.WOLF.create(h.getLevel());wolf.setTame(true);wolf.setOwnerUUID(UUID.randomUUID());wolf.setPos(player.position());
        try {h.assertTrue(!RetrievalEntities.capture(player,id,wolf),"Another player's wolf must be protected");
            var cow=net.minecraft.world.entity.EntityType.COW.create(h.getLevel());cow.setPos(player.position());
            dev.xiaoye.doraemon.momotaro.MomotaroState.tame(cow,player(h,pos));
            h.assertTrue(!RetrievalEntities.capture(player,id,cow),"Another player's Momotaro pet must be protected");cow.discard();h.succeed();
        } finally {wolf.discard();}
    }
    @GameTest(template = "empty")
    public static void brewingRemoteBottleSlotKeepsLimitsAndCallbacks(GameTestHelper h) {
        BlockPos pos=h.absolutePos(new BlockPos(1,1,1));h.getLevel().setBlockAndUpdate(pos,Blocks.BREWING_STAND.defaultBlockState());
        var brewer=(net.minecraft.world.level.block.entity.BrewingStandBlockEntity)h.getLevel().getBlockEntity(pos);
        brewer.setItem(0,net.minecraft.world.item.alchemy.PotionUtils.setPotion(new ItemStack(Items.POTION),net.minecraft.world.item.alchemy.Potions.HEALING));
        ServerPlayer player=player(h,pos);ItemStack bag=new ItemStack(GadgetRegistry.RETRIEVAL_BAG.get());player.setItemInHand(InteractionHand.MAIN_HAND,bag);UUID id=RetrievalBagItem.ensureId(bag);
        h.assertTrue(RetrievalContainers.bind(player,id,pos,"brewer"),"Brewing stand binding failed");
        int[] taken={0};java.util.function.Consumer<net.minecraftforge.event.brewing.PlayerBrewedPotionEvent> listener=event->{if(event.getEntity()==player)taken[0]++;};
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(listener);
        var menu=new RetrievalBagMenu(1,player.getInventory(),id);
        try {
            h.assertTrue(!menu.getSlot(0).mayPlace(new ItemStack(Items.GLASS_BOTTLE)),"Bottles must retain the native one-item limit");
            menu.clicked(0,0,ClickType.PICKUP,player);
            h.assertTrue(menu.getCarried().is(Items.POTION) && brewer.getItem(0).isEmpty() && taken[0]==1,"Potion removal must run the brewing callback exactly once");h.succeed();
        } finally {menu.removed(player);net.minecraftforge.common.MinecraftForge.EVENT_BUS.unregister(listener);}
    }

    @GameTest(template = "gravity_arena")
    public static void doorExitFitsAllSixActualGravityDirections(GameTestHelper h) {
        BlockPos door=h.absolutePos(new BlockPos(8,2,8));
        for(int x=-4;x<=4;x++)for(int z=-4;z<=4;z++)h.getLevel().setBlockAndUpdate(door.offset(x,-1,z),Blocks.STONE.defaultBlockState());
        Player player=h.makeMockPlayer();
        try {
            for(net.minecraft.core.Direction gravity:net.minecraft.core.Direction.values()) {
                dev.xiaoye.doraemon.gravitypaint.GravityManager.state(player).lock(dev.xiaoye.doraemon.gravitypaint.PaintSurface.of(door,gravity.getOpposite()));
                player.setPos(door.getX()+.5,door.getY()+4,door.getZ()+.5);
                var exit=dev.xiaoye.doraemon.anywheredoor.DoorSafety.exit(h.getLevel(),door,net.minecraft.core.Direction.SOUTH,player);
                h.assertTrue(exit!=null,"Open floor must provide a door exit for "+gravity);
                player.setPos(exit);
                h.assertTrue(h.getLevel().noCollision(player,player.getBoundingBox()),"Accepted door exit collides for "+gravity);
            }
            h.succeed();
        } finally {dev.xiaoye.doraemon.gravitypaint.GravityManager.forget(player);player.discard();}
    }

}
