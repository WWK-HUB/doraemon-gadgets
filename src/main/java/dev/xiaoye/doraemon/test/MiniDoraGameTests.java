package dev.xiaoye.doraemon.test;

import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.minidora.*;
import dev.xiaoye.doraemon.registry.GadgetRegistry;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.inventory.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.gametest.*;
import java.util.*;
import java.util.function.Consumer;

@GameTestHolder(DoraemonGadgets.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MiniDoraGameTests {
    private static final List<io.netty.channel.embedded.EmbeddedChannel> channels=new ArrayList<>();
    @AfterBatch(batch="miniDora") public static void close(ServerLevel level){for(var p:List.copyOf(level.players()))if(p.getGameProfile().getName().equals("mini-test"))p.discard();channels.forEach(c->c.finishAndReleaseAll());channels.clear();}
    private static BlockPos at(GameTestHelper h){return h.absolutePos(new BlockPos(4,2,4));}
    private static ItemStack item(){return new ItemStack(GadgetRegistry.MINI_DORA.get());}
    private static ServerPlayer player(GameTestHelper h){
        var p=new ServerPlayer(h.getLevel().getServer(),h.getLevel(),new com.mojang.authlib.GameProfile(UUID.randomUUID(),"mini-test"));
        var wire=new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND){@Override public void send(net.minecraft.network.protocol.Packet<?> packet){}@Override public boolean isConnected(){return true;}};
        channels.add(new io.netty.channel.embedded.EmbeddedChannel(wire));p.connection=new net.minecraft.server.network.ServerGamePacketListenerImpl(p.server,wire,p);
        var a=at(h);p.setPos(a.getX()+.5,a.getY(),a.getZ()-2);p.getAbilities().instabuild=false;p.getInventory().selected=0;p.setItemInHand(InteractionHand.MAIN_HAND,item());
        for(int x=0;x<16;x++)for(int z=0;z<16;z++){
            var floor=h.absolutePos(new BlockPos(x,1,z));h.getLevel().setBlockAndUpdate(floor,Blocks.STONE.defaultBlockState());
            for(int y=1;y<5;y++)h.getLevel().setBlockAndUpdate(floor.above(y),Blocks.AIR.defaultBlockState());
        }return p;
    }
    private static InteractionResult place(GameTestHelper h,ServerPlayer p,BlockPos a){return GadgetRegistry.MINI_DORA.get().useOn(new UseOnContext(p,InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(a.below()),Direction.UP,a.below(),false)));}
    private static MiniDoraEntity robot(GameTestHelper h,ServerPlayer p){
        h.assertTrue(place(h,p,at(h)).consumesAction(),"Robot deployment must succeed");
        return h.getLevel().getEntitiesOfClass(MiniDoraEntity.class,new AABB(at(h)).inflate(1),e->e.record()!=null).get(0);
    }
    private static ItemStack packed(ServerPlayer p){return p.getInventory().items.stream().filter(s->s.is(GadgetRegistry.MINI_DORA.get())).findFirst().orElse(ItemStack.EMPTY);}
    @GameTest(template="door_arena",batch="miniDora") public static void defaultItemHasOneStackRedShellAndFullEnergy(GameTestHelper h){
        var stack=item();h.assertTrue(stack.getMaxStackSize()==1&&MiniDoraItem.color(stack)==DyeColor.RED.getId()&&MiniDoraItem.energy(stack)==1000&&MiniDoraItem.id(stack)==null,"Pristine defaults and unbound identity");h.succeed();
    }
    @GameTest(template="door_arena",batch="miniDora") public static void spawnCallbacksSeeTheOriginalAlreadyTransferred(GameTestHelper h){
        var p=player(h);boolean[] observed={false};Consumer<net.minecraftforge.event.entity.EntityJoinLevelEvent> see=e->{if(e.getEntity() instanceof MiniDoraEntity){observed[0]=true;h.assertTrue(p.getMainHandItem().isEmpty(),"Spawn cannot expose both the item and a usable robot");}};
        MinecraftForge.EVENT_BUS.addListener(see);try{var robot=robot(h,p);h.assertTrue(observed[0]&&robot.record().owner.equals(p.getUUID())&&MiniDoraData.get(p.server).deployed(p.getUUID())==1,"Single identity and owner assigned");}finally{MinecraftForge.EVENT_BUS.unregister(see);}h.succeed();
    }
    @GameTest(template="door_arena",batch="miniDora") public static void canceledDeploymentRestoresTheExactOriginalItem(GameTestHelper h){
        var p=player(h);p.getMainHandItem().getOrCreateTag().putString("third_party:data","kept");var before=p.getMainHandItem().save(new CompoundTag());
        Consumer<net.minecraftforge.event.entity.EntityJoinLevelEvent> cancel=e->{if(e.getEntity() instanceof MiniDoraEntity)e.setCanceled(true);};MinecraftForge.EVENT_BUS.addListener(cancel);
        try{h.assertTrue(!place(h,p,at(h)).consumesAction()&&p.getMainHandItem().save(new CompoundTag()).equals(before),"Canceled spawning leaves the original byte-for-byte data and count");
            h.assertTrue(MiniDoraData.get(p.server).deployed(p.getUUID())==0,"No ghost deployment reservation");}finally{MinecraftForge.EVENT_BUS.unregister(cancel);}h.succeed();
    }
    @GameTest(template="door_arena",batch="miniDora") public static void deploymentCapIncludesUnloadedLostAndOtherDimensionRecords(GameTestHelper h){
        var p=player(h);var data=MiniDoraData.get(p.server);
        for(int i=0;i<3;i++){p.setItemInHand(InteractionHand.MAIN_HAND,item());h.assertTrue(place(h,p,at(h).offset(i*2,0,0)).consumesAction(),"First three deployments permitted");}
        var first=data.owned(p.getUUID()).get(0);first.dimension=net.minecraft.resources.ResourceLocation.parse("minecraft:the_nether");
        var second=data.owned(p.getUUID()).get(1);second.phase=MiniDoraData.Phase.LOST;
        for(var e:h.getLevel().getEntitiesOfClass(MiniDoraEntity.class,new AABB(at(h)).inflate(7)))e.remove(Entity.RemovalReason.UNLOADED_TO_CHUNK);
        p.setItemInHand(InteractionHand.MAIN_HAND,item());h.assertTrue(!place(h,p,at(h).offset(6,0,0)).consumesAction()&&p.getMainHandItem().getCount()==1&&data.deployed(p.getUUID())==3,"No fourth robot after unload/dimension/loss");h.succeed();
    }
    @GameTest(template="door_arena",batch="miniDora") public static void reclaimPreservesOriginalIdentityContentsEnergyColorAndCapabilitiesNbt(GameTestHelper h){
        var p=player(h);p.getMainHandItem().setHoverName(net.minecraft.network.chat.Component.literal("My little robot"));p.getMainHandItem().getOrCreateTag().putString("external:payload","original");
        var bot=robot(h,p);var r=bot.record();var id=r.id;var stack=new ItemStack(Items.DIAMOND_SWORD);stack.setDamageValue(17);stack.enchant(net.minecraft.world.item.enchantment.Enchantments.SHARPNESS,3);stack.getOrCreateTag().putString("external:energy","charged");
        r.pocket.setItem(7,stack);r.energy=333;r.color=DyeColor.GREEN.getId();
        h.assertTrue(MiniDoraItem.recover(p,r)&&bot.isRemoved(),"One active robot retires");var back=packed(p);
        h.assertTrue(id.equals(MiniDoraItem.id(back))&&MiniDoraItem.energy(back)==333&&MiniDoraItem.color(back)==DyeColor.GREEN.getId(),"Same identity, charge and color");
        h.assertTrue(MiniDoraItem.state(back).getList("Pocket",Tag.TAG_COMPOUND).getCompound(7).equals(stack.save(new CompoundTag()))&&back.getTag().getString("external:payload").equals("original"),"Complete original and pocket NBT retained");
        h.assertTrue(!MiniDoraItem.recover(p,r),"Repeated recovery cannot duplicate an item");h.succeed();
    }
    @GameTest(template="door_arena",batch="miniDora") public static void fullInventoryUsesOneQueuedDeliveryWithoutDroppingThePocket(GameTestHelper h){
        var p=player(h);var bot=robot(h,p);var r=bot.record();r.pocket.setItem(0,new ItemStack(Items.DIAMOND,7));for(int i=0;i<36;i++)p.getInventory().setItem(i,new ItemStack(Items.COBBLESTONE,64));
        h.assertTrue(MiniDoraItem.recover(p,r)&&r.phase==MiniDoraData.Phase.QUEUED&&bot.isRemoved()&&packed(p).isEmpty(),"Full inventory safely queues one packed identity");
        h.assertTrue(h.getLevel().getEntitiesOfClass(ItemEntity.class,new AABB(at(h)).inflate(4)).isEmpty(),"No loose duplicate inventory drop");
        p.getInventory().setItem(0,ItemStack.EMPTY);h.assertTrue(MiniDoraItem.recover(p,r)&&r.phase==MiniDoraData.Phase.ITEM&&!packed(p).isEmpty(),"Queued original can be claimed once space is free");h.succeed();
    }
    @GameTest(template="door_arena",batch="miniDora") public static void staleItemAndLateEntityCannotRegainAuthorityAfterRecall(GameTestHelper h){
        var p=player(h);var bot=robot(h,p);var r=bot.record();var oldEntity=bot.saveWithoutId(new CompoundTag());var oldCredential=r.credential;
        MiniDoraItem.recover(p,r);var returned=packed(p).copy();var stale=returned.copy();p.setItemInHand(InteractionHand.MAIN_HAND,returned);var active=robot(h,p);
        var late=new MiniDoraEntity(GadgetRegistry.MINI_DORA_ENTITY.get(),h.getLevel());late.load(oldEntity);
        h.assertTrue(late.record()==null&&!r.credential.equals(oldCredential),"Prior instance credential is permanently stale");late.tick();h.assertTrue(late.isRemoved(),"Late-loaded old entity retires without a refund");
        p.setItemInHand(InteractionHand.MAIN_HAND,stale);h.assertTrue(!place(h,p,at(h).offset(3,0,0)).consumesAction()&&active.record()!=null,"An old summon item cannot duplicate the active pocket");h.succeed();
    }

    private static boolean craft(ServerPlayer p,ItemStack material,boolean table){
        AbstractContainerMenu menu=table?new CraftingMenu(17,p.getInventory(),ContainerLevelAccess.create(p.serverLevel(),p.blockPosition().below())):p.inventoryMenu;p.containerMenu=menu;
        var grid=MiniDoraCrafting.grid(menu);var input=p.getMainHandItem();p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);grid.setItem(0,input);grid.setItem(grid.getContainerSize()-1,material);
        boolean ready=menu.getSlot(0).hasItem();menu.clicked(0,0,ClickType.QUICK_MOVE,p);menu.removed(p);p.containerMenu=p.inventoryMenu;
        for(int i=0;i<36;i++)if(p.getInventory().getItem(i).is(GadgetRegistry.MINI_DORA.get())){
            if(i!=p.getInventory().selected){var result=p.getInventory().getItem(i);p.getInventory().setItem(i,p.getMainHandItem());p.setItemInHand(InteractionHand.MAIN_HAND,result);}break;
        }return ready;
    }
    @GameTest(template="door_arena",batch="miniDora") public static void sixteenDyeRecipesKeepOneIdentityPocketAndIndependentEnergy(GameTestHelper h){
        var p=player(h);var bot=robot(h,p);var r=bot.record();r.energy=417;r.pickup=true;r.light=true;r.pocket.setItem(3,new ItemStack(Items.EMERALD,9));var id=r.id;MiniDoraItem.recover(p,r);
        for(var dye:DyeColor.values()){
            boolean same=r.color==dye.getId();int before=p.getInventory().countItem(DyeItem.byColor(dye));
            h.assertTrue(craft(p,new ItemStack(DyeItem.byColor(dye)),dye.getId()%2==0)!=same,"Exact dye output/no-op for "+dye);
            h.assertTrue(r.color==dye.getId()&&p.getInventory().countItem(DyeItem.byColor(dye))==before+(same?1:0),"Exactly one dye spent when color changes");
            h.assertTrue(r.id.equals(id)&&r.energy==417&&r.pickup&&r.light&&r.pocket.getItem(3).getCount()==9&&MiniDoraItem.carried(p,p.getMainHandItem())==r,"Craft retains identity, valid credential and every nonappearance field");
        }h.succeed();
    }
    @GameTest(template="door_arena",batch="miniDora") public static void redstoneRecipesChargeByTwoHundredFiftyAndNeverConsumeAtFull(GameTestHelper h){
        var p=player(h);var bot=robot(h,p);var r=bot.record();r.energy=500;MiniDoraItem.recover(p,r);
        h.assertTrue(craft(p,new ItemStack(Items.REDSTONE),false)&&r.energy==750&&p.getInventory().countItem(Items.REDSTONE)==0,"2x2 craft restores 250");
        h.assertTrue(craft(p,new ItemStack(Items.REDSTONE),true)&&r.energy==1000,"3x3 craft restores 250");
        h.assertTrue(!craft(p,new ItemStack(Items.REDSTONE),false)&&p.getInventory().countItem(Items.REDSTONE)==1&&r.energy==1000,"Full robot returns no result and consumes no dust");
        r.energy=990;p.getMainHandItem().getOrCreateTagElement(MiniDoraData.KEY).putInt("Energy",990);
        h.assertTrue(craft(p,new ItemStack(Items.REDSTONE),true)&&r.energy==1000&&p.getInventory().countItem(Items.REDSTONE)==1,"Charge clamps without consuming previous spare dust");h.succeed();
    }
    @GameTest(template="door_arena",batch="miniDora") public static void lethalDamageShutsDownWithoutDroppingOrClearingInventory(GameTestHelper h){
        var p=player(h);var bot=robot(h,p);var r=bot.record();r.pocket.setItem(0,new ItemStack(Items.NETHERITE_INGOT,4));bot.hurt(h.getLevel().damageSources().generic(),1000);
        h.assertTrue(!bot.isRemoved()&&r.shutdown&&r.pocket.getItem(0).getCount()==4&&r.health==1,"Lethal damage preserves one stopped robot and its inventory");
        var iron=new ItemStack(Items.IRON_INGOT,1);h.assertTrue(MiniDoraItem.modify(p,r,iron)&&!r.shutdown&&r.health==20&&iron.isEmpty(),"One iron repairs safe shutdown without refilling energy");h.succeed();
    }
    @GameTest(template="door_arena",batch="miniDora") public static void unknownItemDataStaysRawAndCannotBeExtractedAsABarrier(GameTestHelper h){
        var p=player(h);var bot=robot(h,p);var r=bot.record();ListTag raw=new ListTag();var lost=new CompoundTag();lost.putString("id","missing_mod:power_cell");lost.putByte("Count",(byte)1);lost.put("tag",new CompoundTag());raw.add(lost);r.pocket.load(raw);
        h.assertTrue(r.pocket.missing(0)&&r.pocket.getItem(0).is(Items.BARRIER)&&r.pocket.removeItem(0,1).isEmpty(),"Missing items remain occupied and cannot turn into a barrier item");
        h.assertTrue(r.pocket.save().getCompound(0).equals(lost),"Full unknown payload remains intact");h.succeed();
    }
    @GameTest(template="door_arena",batch="miniDora") public static void riskyStorageItemsCannotNestInsideThePocket(GameTestHelper h){
        for(var stack:List.of(item(),new ItemStack(GadgetRegistry.BAG.get()),new ItemStack(GadgetRegistry.RETRIEVAL_BAG.get()),new ItemStack(Items.SHULKER_BOX),new ItemStack(Items.BUNDLE)))h.assertTrue(!MiniDoraPocket.allowed(stack),"Dangerous nested inventory rejected: "+stack);
        var named=new ItemStack(Items.DIAMOND_SWORD);named.getOrCreateTag().putString("external:metadata","preserve");h.assertTrue(MiniDoraPocket.allowed(named),"Ordinary custom NBT is not destroyed or blindly rejected");h.succeed();
    }
    @GameTest(template="door_arena",batch="miniDora") public static void atomicPickupReceiptsRejectTheOldItemEntityAfterReload(GameTestHelper h){
        var p=player(h);var bot=robot(h,p);var r=bot.record();var drop=new ItemEntity(h.getLevel(),bot.getX()+.4,bot.getY(),bot.getZ(),new ItemStack(Items.DIAMOND,5));drop.setNoPickUpDelay();h.getLevel().addFreshEntity(drop);var saved=drop.saveWithoutId(new CompoundTag());
        h.assertTrue(bot.pick(drop,p)&&drop.isRemoved()&&r.pocket.getItem(0).getCount()==5&&r.energy==999,"Actual stack transfers once for one energy");
        var late=new ItemEntity(EntityType.ITEM,h.getLevel());late.load(saved);h.assertTrue(!h.getLevel().addFreshEntity(late),"A consumed source cannot return after loading an old chunk snapshot");h.succeed();
    }
    @GameTest(template="door_arena",batch="miniDora") public static void pickupHonorsDelayOwnershipProtectionDistanceAndCapacity(GameTestHelper h){
        var p=player(h);var bot=robot(h,p);var r=bot.record();var drop=new ItemEntity(h.getLevel(),bot.getX(),bot.getY(),bot.getZ(),new ItemStack(Items.EMERALD,64));drop.setDefaultPickUpDelay();h.getLevel().addFreshEntity(drop);
        h.assertTrue(!bot.pick(drop,p),"Pickup delay respected");drop.setNoPickUpDelay();drop.setTarget(UUID.randomUUID());h.assertTrue(!bot.pick(drop,p),"Foreign ownership respected");drop.setTarget(null);
        drop.setPos(bot.getX()+3,bot.getY(),bot.getZ());h.assertTrue(!bot.pick(drop,p),"Search radius never permits remote inventory transfer");drop.setPos(bot.position());
        for(int i=0;i<27;i++)r.pocket.setItem(i,new ItemStack(Items.COBBLESTONE,64));h.assertTrue(!bot.pick(drop,p)&&drop.getItem().getCount()==64&&r.energy==1000,"Full pocket leaves drop and energy untouched");h.succeed();
    }
    @GameTest(template="door_arena",batch="miniDora") public static void interruptedTransactionUsesTheDurablePlayerReceiptToChooseOneInventory(GameTestHelper h){
        var p=player(h);var bot=robot(h,p);var r=bot.record();var data=MiniDoraData.get(p.server);var before=r.save();r.energy=123;data.prepare(r,before,p);
        data.resolve(p);h.assertTrue(r.energy==1000&&r.pending==null,"Unsaved actor file rolls robot back");
        before=r.save();r.energy=321;data.prepare(r,before,p);p.getPersistentData().putUUID(MiniDoraData.RECEIPT,r.pending.getUUID("Receipt"));data.savePlayer(p);
        data.resolve(p);h.assertTrue(r.energy==321&&r.pending==null,"Saved actor receipt commits the post-state exactly once");h.succeed();
    }
    @GameTest(template="door_arena",batch="miniDora") public static void nativeInventoryClicksKeepHalfStacksShiftMovesAndCursorRecovery(GameTestHelper h){
        var p=player(h);var bot=robot(h,p);var r=bot.record();r.pocket.setItem(0,new ItemStack(Items.DIAMOND,10));var menu=new MiniDoraMenu(9,p.getInventory(),bot,UUID.randomUUID());p.containerMenu=menu;
        menu.clicked(0,1,ClickType.PICKUP,p);h.assertTrue(menu.getCarried().getCount()==5&&r.pocket.getItem(0).getCount()==5,"Native right-click takes half");
        menu.clicked(1,0,ClickType.PICKUP,p);h.assertTrue(menu.getCarried().isEmpty()&&r.pocket.getItem(1).getCount()==5,"Native click deposits the carried stack");
        menu.clicked(1,0,ClickType.QUICK_MOVE,p);h.assertTrue(r.pocket.getItem(1).isEmpty()&&p.getInventory().countItem(Items.DIAMOND)==5,"Native shift move transfers once");
        menu.clicked(0,0,ClickType.PICKUP,p);menu.removed(p);h.assertTrue(p.getInventory().countItem(Items.DIAMOND)==10&&menu.getCarried().isEmpty(),"Closing returns the cursor without a loose duplicate");h.succeed();
    }

    private static ItemEntity drop(GameTestHelper h,MiniDoraEntity bot,double x,double z,ItemStack stack){var item=new ItemEntity(h.getLevel(),bot.getX()+x,bot.getY(),bot.getZ()+z,stack);item.setNoPickUpDelay();item.setNoGravity(true);item.setDeltaMovement(Vec3.ZERO);h.getLevel().addFreshEntity(item);return item;}
    @GameTest(template="door_arena",batch="miniDora") public static void sixteenNativeShapedRecipesHaveExactColorsAndRejectMixedWool(GameTestHelper h){
        var recipes=h.getLevel().getRecipeManager();var crafter=player(h);
        for(var color:DyeColor.values()){
            var id=net.minecraft.resources.ResourceLocation.parse("doraemon_gadgets:mini_dora"+(color==DyeColor.RED?"":"_"+color.getName()));
            var recipe=recipes.byKey(id).orElseThrow();h.assertTrue(recipe instanceof net.minecraft.world.item.crafting.ShapedRecipe,"Standard shaped recipe remains visible to recipe browsers");
            var grid=new TransientCraftingContainer(new AbstractContainerMenu(null,0){public ItemStack quickMoveStack(Player p,int i){return ItemStack.EMPTY;}public boolean stillValid(Player p){return true;}},3,3);
            var wool=net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse("minecraft:"+color.getName()+"_wool"));
            Item[] materials={wool,Items.DIAMOND,wool,Items.GOLD_INGOT,GadgetRegistry.FUTURE_TECHNOLOGY_CORE.get(),Items.GOLD_INGOT,Items.REDSTONE_BLOCK,Items.CHEST,Items.ENDER_PEARL};
            for(int i=0;i<9;i++)grid.setItem(i,new ItemStack(materials[i],2));
            @SuppressWarnings("unchecked") var shaped=(net.minecraft.world.item.crafting.Recipe<CraftingContainer>)recipe;
            h.assertTrue(shaped.matches(grid,h.getLevel()),"Correct advanced robot recipe: "+color);
            var result=shaped.assemble(grid,h.getLevel().registryAccess());
            h.assertTrue(result.is(GadgetRegistry.MINI_DORA.get())&&result.getCount()==1&&MiniDoraItem.color(result)==color.getId()&&MiniDoraItem.energy(result)==1000&&MiniDoraItem.id(result)==null&&MiniDoraItem.state(result).getList("Pocket",Tag.TAG_COMPOUND).isEmpty(),"Fresh single colored robot, full charge and empty pocket");
            var output=new ResultContainer();output.setItem(0,result.copy());output.setRecipeUsed(recipe);
            new ResultSlot(crafter,grid,output,0,0,0).onTake(crafter,result.copy());
            for(int i=0;i<9;i++)h.assertTrue(grid.getItem(i).is(materials[i])&&grid.getItem(i).getCount()==1,"Native crafting spends one of every ingredient exactly once");
            for(var other:DyeColor.values())if(other!=color){grid.setItem(2,new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse("minecraft:"+other.getName()+"_wool"))));h.assertTrue(!shaped.matches(grid,h.getLevel()),"Mixed wool cannot match "+color+"/"+other);}
            grid.setItem(2,new ItemStack(wool));grid.setItem(7,new ItemStack(Items.BARREL));h.assertTrue(!shaped.matches(grid,h.getLevel()),"Other seven ingredients are fixed");
        }h.succeed();
    }
    @GameTest(template="door_arena",batch="miniDora") public static void nonOwnerAndReplayedMenuRequestsCannotChangeOrExtractState(GameTestHelper h){
        var p=player(h);var bot=robot(h,p);var r=bot.record();var stranger=player(h);var session=UUID.randomUUID();var menu=new MiniDoraMenu(10,p.getInventory(),bot,session);p.containerMenu=menu;r.pocket.setItem(0,new ItemStack(Items.DIAMOND,7));
        h.assertTrue(!bot.accessible(stranger)&&!MiniDoraItem.recover(stranger,r)&&!MiniDoraItem.modify(stranger,r,new ItemStack(Items.YELLOW_DYE)),"Only owner may control, reclaim or dye");
        var foreign=new MiniDoraMenu(11,stranger.getInventory(),bot,UUID.randomUUID());stranger.containerMenu=foreign;foreign.clicked(0,0,ClickType.PICKUP,stranger);h.assertTrue(foreign.getCarried().isEmpty()&&r.pocket.getItem(0).getCount()==7,"Foreign native clicks cannot extract contents");
        h.assertTrue(!menu.request(p,r.id,UUID.randomUUID(),1,2,null),"Forged session rejected");
        boolean old=r.pickup;h.assertTrue(menu.request(p,r.id,session,2,2,null)&&r.pickup!=old,"Owner request accepted once");h.assertTrue(!menu.request(p,r.id,session,2,2,null)&&r.pickup!=old,"Repeated network sequence cannot toggle twice");menu.removed(p);h.succeed();
    }

    @GameTest(template="door_arena",batch="miniDora") public static void packedCraftingDyeAndChargePreserveContentsAndRevokeOldCredentials(GameTestHelper h){
        var p=player(h);var bot=robot(h,p);var r=bot.record();r.energy=500;r.pocket.setItem(5,new ItemStack(Items.DIAMOND,11));MiniDoraItem.recover(p,r);var credential=r.credential;
        p.getMainHandItem().setHoverName(net.minecraft.network.chat.Component.literal("Renamed after packing"));p.getMainHandItem().getOrCreateTag().putString("external:later","preserved");
        h.assertTrue(craft(p,new ItemStack(Items.YELLOW_DYE),false)&&r.color==DyeColor.YELLOW.getId()&&r.energy==500&&r.pocket.getItem(5).getCount()==11&&!r.credential.equals(credential),"Packed dye changes appearance and revokes the old credential");
        h.assertTrue(craft(p,new ItemStack(Items.REDSTONE),true)&&MiniDoraItem.energy(p.getMainHandItem())==750&&r.pocket.getItem(5).getCount()==11,"Packed charging retains the pocket");
        h.assertTrue(p.getMainHandItem().getHoverName().getString().equals("Renamed after packing")&&p.getMainHandItem().getTag().getString("external:later").equals("preserved"),"Crafting preserves later anvil naming and third-party metadata");
        var deployed=robot(h,p);h.assertTrue(deployed.getCustomName().getString().equals("Renamed after packing"),"Re-deployment retains the renamed original");MiniDoraItem.recover(p,deployed.record());h.succeed();
    }
    @GameTest(template="door_arena",batch="miniDora") public static void radarReportsNearestLoadedDropsWithoutRemoteTransferAndHasCooldown(GameTestHelper h){
        var p=player(h);var bot=robot(h,p);var r=bot.record();var near=drop(h,bot,3,0,new ItemStack(Items.EMERALD,7));var far=drop(h,bot,5,0,new ItemStack(Items.DIAMOND));drop(h,bot,17,0,new ItemStack(Items.GOLD_INGOT));
        h.assertTrue(bot.scan(p)&&r.energy==990&&bot.radar().size()==2&&bot.radar().get(0).id().equals(near.getUUID())&&Math.abs(bot.radar().get(0).distance()-3)<.01&&bot.radar().get(0).bearing()==1,"Radar sorts actual loaded targets within 16 blocks");
        h.assertTrue(!bot.scan(p)&&r.energy==990&&near.getItem().getCount()==7&&r.pocket.isEmpty(),"Cooldown blocks repeated charge, scan never takes items");
        h.assertTrue(bot.select(p,far.getUUID())&&bot.selectedDrop.equals(far.getUUID()),"Owner may choose a physical navigation target");h.succeed();
    }
    @GameTest(template="door_arena",batch="miniDora") public static void competingRobotsCanClaimOnlyOneDrop(GameTestHelper h){
        var p=player(h);var one=robot(h,p);p.setItemInHand(InteractionHand.MAIN_HAND,item());place(h,p,at(h).offset(2,0,0));var two=h.getLevel().getEntitiesOfClass(MiniDoraEntity.class,new AABB(at(h)).inflate(4),e->e!=one).get(0);two.setPos(one.getX()+.6,one.getY(),one.getZ());
        var item=drop(h,one,.3,0,new ItemStack(Items.DIAMOND,13));boolean first=one.pick(item,p),second=two.pick(item,p);
        h.assertTrue(first&&!second&&one.record().pocket.getItem(0).getCount()==13&&two.record().pocket.isEmpty()&&one.record().energy==999&&two.record().energy==1000,"One physical source produces one stack and one charge across two independent robots");h.succeed();
    }
    @GameTest(template="door_arena",batch="miniDora") public static void pickupRespectsForgeCancellationAndUnknownProtectionMetadata(GameTestHelper h){
        var p=player(h);var bot=robot(h,p);var item=drop(h,bot,0,0,new ItemStack(Items.DIAMOND));Consumer<net.minecraftforge.event.entity.player.EntityItemPickupEvent> cancel=e->e.setCanceled(true);MinecraftForge.EVENT_BUS.addListener(cancel);
        try{h.assertTrue(!bot.pick(item,p)&&!item.isRemoved(),"Forge pickup cancellation is respected");}finally{MinecraftForge.EVENT_BUS.unregister(cancel);}
        item.getPersistentData().putBoolean("unknown:protected",true);h.assertTrue(!bot.pick(item,p)&&bot.record().energy==1000,"Unknown protection data fails closed without spending energy");h.succeed();
    }
    @GameTest(template="door_arena",batch="miniDora",timeoutTicks=120) public static void enabledAiWalksToOwnerWithoutEnergyOrInstantTeleport(GameTestHelper h){
        var p=player(h);var bot=robot(h,p);h.getLevel().addNewPlayer(p);bot.record().defense=false;bot.record().pickup=false;p.setPos(bot.getX()+8,bot.getY(),bot.getZ());var start=bot.position();
        h.runAfterDelay(5,()->h.assertTrue(bot.position().distanceTo(start)<3,"Walking begins without a close-range teleport"));
        h.runAfterDelay(80,()->{h.assertTrue(!bot.isNoAi()&&bot.position().distanceTo(start)>3&&bot.distanceTo(p)>1.5&&bot.distanceTo(p)<4&&bot.record().energy==1000,"Enabled native AI follows to a comfortable distance for free");p.discard();h.succeed();});
    }
    @GameTest(template="door_arena",batch="miniDora",timeoutTicks=160) public static void enabledAiPhysicallyApproachesDropsAndHonorsStayAndZeroEnergy(GameTestHelper h){
        var p=player(h);var bot=robot(h,p);h.getLevel().addNewPlayer(p);var r=bot.record();r.follow=false;r.pickup=true;r.defense=false;var item=drop(h,bot,5,0,new ItemStack(Items.EMERALD,3));var start=bot.position();
        h.runAfterDelay(10,()->h.assertTrue(!item.isRemoved()&&r.pocket.isEmpty(),"Search radius never vacuums distant drops"));
        h.runAfterDelay(100,()->{h.assertTrue(item.isRemoved()&&r.pocket.getItem(0).getCount()==3&&r.energy==999&&bot.position().distanceTo(start)>2,"Enabled robot walks then transfers at contact: bot="+bot.position()+", item="+item.position()+", removed="+item.isRemoved()+", pocket="+r.pocket.getItem(0)+", energy="+r.energy+", task="+bot.task+", navigation="+bot.getNavigation().isDone()+"");r.energy=0;p.setPos(bot.getX()+7,bot.getY(),bot.getZ());});
        h.runAfterDelay(130,()->{h.assertTrue(bot.distanceToSqr(Vec3.atCenterOf(r.stay))<=36&&r.energy==0,"Stay bounds remain enforced at zero charge");p.discard();h.succeed();});
    }
    @GameTest(template="door_arena",batch="miniDora",timeoutTicks=90) public static void lightingUsesOneEnergyPerSecondAndStopsAtZeroWithoutPlacingBlocks(GameTestHelper h){
        var p=player(h);var bot=robot(h,p);var r=bot.record();r.follow=false;r.light=true;r.energy=2;r.defense=false;bot.refresh();var before=h.getLevel().getBlockState(bot.blockPosition());
        h.runAfterDelay(21,()->h.assertTrue(r.energy==1&&bot.lit(),"One light charge per twenty ticks"));
        h.runAfterDelay(42,()->{h.assertTrue(r.energy==0&&!bot.lit()&&!r.shutdown&&r.pocket.isEmpty()&&h.getLevel().getBlockState(bot.blockPosition()).equals(before),"Empty lamp leaves no blocks or fatal shutdown");h.succeed();});
    }
    @GameTest(template="door_arena",batch="miniDora",timeoutTicks=90) public static void miniCannonKnocksHostileBackWithoutDamageOrRapidFire(GameTestHelper h){
        var p=player(h);var bot=robot(h,p);h.getLevel().addNewPlayer(p);var r=bot.record();r.follow=false;r.pickup=false;r.defense=true;
        var zombie=EntityType.HUSK.create(h.getLevel());zombie.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED).setBaseValue(0);zombie.setPos(bot.getX()+2,bot.getY(),bot.getZ());zombie.setTarget(p);h.getLevel().addFreshEntity(zombie);float health=zombie.getHealth();
        h.runAfterDelay(21,()->{h.assertTrue(r.energy==975&&zombie.getHealth()==health&&zombie.getX()>bot.getX()+2,"Zero damage native knockback spends 25: energy="+r.energy+", health="+zombie.getHealth()+", position="+zombie.position()+", bot="+bot.position()+", owner="+bot.owner()+"");});
        h.runAfterDelay(39,()->{h.assertTrue(r.energy==975&&zombie.getHealth()==health,"Forty-tick cooldown prevents a second shot");p.discard();h.succeed();});
    }
    @GameTest(template="door_arena",batch="miniDora",timeoutTicks=60) public static void miniCannonIgnoresAnimalsPlayersFriendsAndKnockbackImmuneEnemies(GameTestHelper h){
        var p=player(h);var bot=robot(h,p);h.getLevel().addNewPlayer(p);var r=bot.record();r.follow=false;r.pickup=false;r.defense=true;
        var cow=EntityType.COW.create(h.getLevel());cow.setNoAi(true);cow.setPos(bot.getX()+1,bot.getY(),bot.getZ());h.getLevel().addFreshEntity(cow);
        var zombie=EntityType.HUSK.create(h.getLevel());zombie.setNoAi(true);zombie.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);zombie.setPos(bot.getX()+2,bot.getY(),bot.getZ());zombie.setTarget(p);h.getLevel().addFreshEntity(zombie);
        h.runAfterDelay(41,()->{h.assertTrue(r.energy==1000&&cow.getHealth()==cow.getMaxHealth()&&p.getHealth()==p.getMaxHealth(),"Harmless entities and immune enemies do not cause an energy-consuming shot");p.discard();h.succeed();});
    }
    @GameTest(template="door_arena",batch="miniDora") public static void voidRecallAndLedgerSerializationPreserveOnePocketAndRevokeLateInstances(GameTestHelper h){
        var p=player(h);var bot=robot(h,p);var r=bot.record();r.pocket.setItem(8,new ItemStack(Items.DIAMOND,19));var old=bot.saveWithoutId(new CompoundTag());bot.hurt(h.getLevel().damageSources().fellOutOfWorld(),1000);
        h.assertTrue(bot.isRemoved()&&r.phase==MiniDoraData.Phase.LOST&&MiniDoraData.get(p.server).deployed(p.getUUID())==1,"Void keeps a deployment reservation and authoritative inventory");
        h.assertTrue(MiniDoraItem.recover(p,r)&&MiniDoraData.get(p.server).deployed(p.getUUID())==0,"Owner recall releases only the retired identity");
        var restored=MiniDoraData.load(MiniDoraData.get(p.server).save(new CompoundTag()));var saved=restored.find(r.id);
        h.assertTrue(saved.phase==MiniDoraData.Phase.ITEM&&saved.pocket.getItem(8).getCount()==19&&saved.credential.equals(r.credential),"Persistent ledger roundtrip retains phase, lease and full inventory");
        var late=new MiniDoraEntity(GadgetRegistry.MINI_DORA_ENTITY.get(),h.getLevel());late.load(old);late.tick();h.assertTrue(late.isRemoved(),"Old chunk instance cannot regain authority after recovery");h.succeed();
    }

    @GameTest(template="door_arena",batch="miniDora",timeoutTicks=210) public static void distantStuckRobotWaitsBeforeSafeCatchupAndNeverTeleportsInsideBlocks(GameTestHelper h){
        var p=player(h);var bot=robot(h,p);var r=bot.record();r.pickup=false;r.defense=false;var base=new BlockPos(at(h).getX(),220,at(h).getZ());
        for(int x=-2;x<34;x++)for(int z=-5;z<=5;z++){h.getLevel().setBlockAndUpdate(base.offset(x,-1,z),Blocks.STONE.defaultBlockState());for(int y=0;y<4;y++)h.getLevel().setBlockAndUpdate(base.offset(x,y,z),Blocks.AIR.defaultBlockState());}
        bot.teleportTo(base.getX()+.5,220,base.getZ()+.5);p.setPos(base.getX()+27.5,220,base.getZ()+.5);h.getLevel().addNewPlayer(p);
        for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++)if(x!=0||z!=0)for(int y=0;y<2;y++)h.getLevel().setBlockAndUpdate(base.offset(x,y,z),Blocks.STONE.defaultBlockState());
        h.runAfterDelay(50,()->h.assertTrue(bot.distanceToSqr(p)>24*24&&bot.distanceToSqr(Vec3.atCenterOf(base))<2,"Twenty-four blocks starts a pathing check, never immediate teleport"));
        h.runAfterDelay(160,()->{h.assertTrue(bot.distanceTo(p)<5&&MiniDoraEntity.safeSpot(h.getLevel(),bot.blockPosition(),bot),"Sustained native path failure permits one supported collision-free catchup");p.discard();h.succeed();});
    }
    @GameTest(template="door_arena",batch="miniDora",timeoutTicks=150) public static void nativeFollowPathsAroundARealWall(GameTestHelper h){
        var p=player(h);var bot=robot(h,p);h.getLevel().addNewPlayer(p);bot.record().pickup=false;bot.record().defense=false;p.setPos(bot.getX()+8,bot.getY(),bot.getZ());
        for(int z=-2;z<=2;z++)for(int y=0;y<2;y++)h.getLevel().setBlockAndUpdate(at(h).offset(4,y,z),Blocks.STONE.defaultBlockState());
        h.runAfterDelay(120,()->{h.assertTrue(bot.distanceTo(p)<4&&bot.getX()>at(h).getX()+5,"Enabled native navigation must walk around a two-block wall");p.discard();h.succeed();});
    }
    @GameTest(template="door_arena",batch="miniDora") public static void closeDropBehindSolidWallCannotEnterPocket(GameTestHelper h){
        var p=player(h);var bot=robot(h,p);var source=drop(h,bot,1.2,0,new ItemStack(Items.DIAMOND));h.getLevel().setBlockAndUpdate(at(h).offset(1,0,0),Blocks.STONE.defaultBlockState());h.getLevel().setBlockAndUpdate(at(h).offset(1,1,0),Blocks.STONE.defaultBlockState());
        h.assertTrue(!bot.pick(source,p)&&!source.isRemoved()&&bot.record().pocket.isEmpty()&&bot.record().energy==1000,"Even a nearby source requires line of sight and physical contact");h.succeed();
    }

    @GameTest(template="door_arena",batch="miniDora") public static void corruptLifecycleDataLocksRecoveryInsteadOfGuessingAReplacement(GameTestHelper h){
        var p=player(h);var bot=robot(h,p);var root=MiniDoraData.get(p.server).save(new CompoundTag());root.getList("Robots",Tag.TAG_COMPOUND).getCompound(0).putString("Phase","INVALID_PHASE");
        h.assertTrue(!MiniDoraData.load(root).certain(),"Unrecognized lifecycle data must lock operations, never guess a replacement");h.succeed();
    }
    @GameTest(template="door_arena",batch="miniDora") public static void repeatCloseCannotDeleteAQueuedFullInventoryCursor(GameTestHelper h){
        var p=player(h);var bot=robot(h,p);for(int i=0;i<36;i++)p.getInventory().setItem(i,new ItemStack(Items.COBBLESTONE,64));var menu=new MiniDoraMenu(7,p.getInventory(),bot,UUID.randomUUID());p.containerMenu=menu;menu.setCarried(new ItemStack(Items.DIAMOND,9));
        menu.removed(p);menu.removed(p);h.assertTrue(ItemStack.of(p.getPersistentData().getCompound(MiniDoraData.CURSOR)).getCount()==9,"Repeated removal never clears the queued original cursor");p.containerMenu=p.inventoryMenu;p.getInventory().setItem(0,ItemStack.EMPTY);MiniDoraEvents.restoreCursor(p);MiniDoraEvents.restoreCursor(p);
        h.assertTrue(p.getInventory().countItem(Items.DIAMOND)==9&&!p.getPersistentData().contains(MiniDoraData.CURSOR),"Queued cursor returns exactly once after space is available");h.succeed();
    }
    @GameTest(template="door_arena",batch="miniDora") public static void safePlacementRejectsOpenFireAndOtherNonCollidingHazards(GameTestHelper h){
        var p=player(h);var bot=robot(h,p);var candidate=at(h).offset(3,0,0);
        for(var hazard:List.of(Blocks.FIRE,Blocks.SOUL_FIRE,Blocks.SWEET_BERRY_BUSH,Blocks.WITHER_ROSE,Blocks.POWDER_SNOW)){h.getLevel().setBlockAndUpdate(candidate.below(),(hazard==Blocks.SOUL_FIRE?Blocks.SOUL_SOIL:hazard==Blocks.SWEET_BERRY_BUSH||hazard==Blocks.WITHER_ROSE?Blocks.DIRT:Blocks.STONE).defaultBlockState());h.getLevel().setBlockAndUpdate(candidate,hazard.defaultBlockState());h.assertTrue(!MiniDoraEntity.safeSpot(h.getLevel(),candidate,bot),"No teleport into "+hazard);}
        h.succeed();
    }

    @GameTest(template="door_arena",batch="miniDora") public static void corruptPendingRecoveryLocksRatherThanCrashingOrReplacingInventory(GameTestHelper h){
        var p=player(h);var bot=robot(h,p);var r=bot.record();var root=MiniDoraData.get(p.server).save(new CompoundTag());var n=root.getList("Robots",Tag.TAG_COMPOUND).stream().map(v->(CompoundTag)v).filter(v->v.getUUID("Id").equals(r.id)).findFirst().orElseThrow();
        var pending=new CompoundTag();var receipt=UUID.randomUUID();pending.putUUID("Actor",p.getUUID());pending.putUUID("Receipt",receipt);pending.put("Before",r.save());var after=r.save();after.putString("Phase","CORRUPT_PHASE");pending.put("After",after);n.put("Pending",pending);p.getPersistentData().putUUID(MiniDoraData.RECEIPT,receipt);
        var detached=MiniDoraData.load(root);detached.resolve(p);h.assertTrue(!detached.certain()&&detached.find(r.id).pending!=null&&detached.find(r.id).phase==MiniDoraData.Phase.DEPLOYED,"Malformed pending state retains the locked original without an exception or new inventory");
        for(String key:List.of("Actor","Receipt","Before","After")){var malformed=root.copy();var entry=malformed.getList("Robots",Tag.TAG_COMPOUND).stream().map(v->(CompoundTag)v).filter(v->v.getUUID("Id").equals(r.id)).findFirst().orElseThrow();entry.getCompound("Pending").remove(key);var invalid=MiniDoraData.load(malformed);invalid.resolve(p);h.assertTrue(!invalid.certain(),"Incomplete transaction metadata locks recovery: "+key);}h.succeed();
    }

    @GameTest(template="door_arena",batch="miniDora") public static void creativeTabContainsSixteenDistinctFreshColoredRobots(GameTestHelper h){
        var tab=GadgetRegistry.GADGET_TAB.get();tab.buildContents(new CreativeModeTab.ItemDisplayParameters(net.minecraft.world.flag.FeatureFlags.DEFAULT_FLAGS,true,h.getLevel().registryAccess()));
        var stacks=tab.getDisplayItems().stream().filter(st->st.is(GadgetRegistry.MINI_DORA.get())).toList();var colors=new HashSet<Integer>();
        for(var stack:stacks){colors.add(MiniDoraItem.color(stack));h.assertTrue(stack.getCount()==1&&MiniDoraItem.energy(stack)==1000&&MiniDoraItem.id(stack)==null,"Creative variants must be fresh full-energy single items");}
        h.assertTrue(stacks.size()==16&&colors.size()==16,"Creative tab and search need all sixteen colored variants");h.succeed();
    }
    @GameTest(template="door_arena",batch="miniDora") public static void maintenancePreviewHasNoSideEffectsAndRejectsWrongOwnerOrStaleIdentity(GameTestHelper h){
        var p=player(h);var bot=robot(h,p);var r=bot.record();MiniDoraItem.recover(p,r);var original=p.getMainHandItem().copy();var grid=p.inventoryMenu.getCraftSlots();p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);grid.setItem(0,original);grid.setItem(1,new ItemStack(Items.BLUE_DYE));var before=r.save();
        var recipe=h.getLevel().getRecipeManager().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING,grid,h.getLevel()).orElseThrow();
        for(int i=0;i<10;i++)h.assertTrue(MiniDoraItem.color(recipe.assemble(grid,h.getLevel().registryAccess()))==DyeColor.BLUE.getId(),"Preview produces the right color");
        h.assertTrue(r.save().equals(before)&&grid.getItem(0).getCount()==1&&grid.getItem(1).getCount()==1,"Preview never commits a credential, consumes ingredients or changes the ledger");
        var stranger=player(h);stranger.inventoryMenu.getCraftSlots().setItem(0,original.copy());stranger.inventoryMenu.getCraftSlots().setItem(1,new ItemStack(Items.BLUE_DYE));
        h.assertTrue(!recipe.matches(stranger.inventoryMenu.getCraftSlots(),h.getLevel()),"A different player cannot maintain an owned robot");r.credential=UUID.randomUUID();h.assertTrue(!recipe.matches(grid,h.getLevel()),"Old copies cannot be maintained");grid.clearContent();stranger.inventoryMenu.getCraftSlots().clearContent();h.succeed();
    }
    @GameTest(template="door_arena",batch="miniDora") public static void nativeMaintenanceClicksJournalGridCursorAndQueueFullInventoryClose(GameTestHelper h) throws Exception{
        var p=player(h);var bot=robot(h,p);var r=bot.record();r.energy=500;MiniDoraItem.recover(p,r);var id=r.id;var original=p.getMainHandItem();p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);var menu=p.inventoryMenu;var grid=menu.getCraftSlots();
        grid.setItem(0,original);grid.setItem(1,new ItemStack(Items.REDSTONE,2));p.containerMenu=menu;menu.clicked(0,0,ClickType.PICKUP,p);
        h.assertTrue(MiniDoraItem.id(menu.getCarried()).equals(id)&&MiniDoraItem.energy(menu.getCarried())==750&&r.energy==750&&grid.getItem(0).isEmpty()&&grid.getItem(1).getCount()==1,"Normal result click changes exactly one robot and consumes one dust");
        var file=net.minecraft.nbt.NbtIo.readCompressed(p.server.getWorldPath(net.minecraft.world.level.storage.LevelResource.PLAYER_DATA_DIR).resolve(p.getStringUUID()+".dat").toFile());
        h.assertTrue(file.getCompound("ForgeData").getList(MiniDoraCrafting.GRID,Tag.TAG_COMPOUND).getCompound(1).getByte("Count")==1&&ItemStack.of(file.getCompound("ForgeData").getCompound(MiniDoraData.CURSOR)).is(GadgetRegistry.MINI_DORA.get()),"Actual atomic player file includes remaining grid and output cursor together");
        for(int i=0;i<36;i++)p.getInventory().setItem(i,new ItemStack(Items.COBBLESTONE,64));menu.removed(p);menu.removed(p);
        h.assertTrue(p.getPersistentData().getList(MiniDoraCrafting.RETURNS,Tag.TAG_COMPOUND).size()==2&&h.getLevel().getEntitiesOfClass(ItemEntity.class,new AABB(at(h)).inflate(4)).isEmpty(),"Full inventory close queues original robot and leftover dust once without drops");
        p.getInventory().setItem(0,ItemStack.EMPTY);p.getInventory().setItem(1,ItemStack.EMPTY);MiniDoraCrafting.restoreQueued(p);MiniDoraCrafting.restoreQueued(p);
        h.assertTrue(p.getInventory().countItem(GadgetRegistry.MINI_DORA.get())==1&&p.getInventory().countItem(Items.REDSTONE)==1&&!p.getPersistentData().contains(MiniDoraCrafting.GRID)&&!p.getPersistentData().contains(MiniDoraCrafting.RETURNS),"Queued grid and cursor restore exactly once");h.succeed();
    }

    @GameTest(template="door_arena",batch="miniDora") public static void recipeBookFilledGridIsIncludedInNativeAutosaveWithoutAMouseClick(GameTestHelper h) throws Exception{
        var p=player(h);var bot=robot(h,p);var r=bot.record();MiniDoraItem.recover(p,r);var source=p.getMainHandItem();p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);var grid=p.inventoryMenu.getCraftSlots();grid.setItem(0,source);grid.setItem(1,new ItemStack(Items.BLUE_DYE));
        // Recipe book / integration transfers may populate the native grid without calling menu.clicked.
        MiniDoraData.get(p.server).savePlayer(p);var file=NbtIo.readCompressed(p.server.getWorldPath(net.minecraft.world.level.storage.LevelResource.PLAYER_DATA_DIR).resolve(p.getStringUUID()+".dat").toFile());
        h.assertTrue(ItemStack.of(file.getCompound("ForgeData").getList(MiniDoraCrafting.GRID,Tag.TAG_COMPOUND).getCompound(0)).is(GadgetRegistry.MINI_DORA.get()),"Native player autosave must mirror an automatically filled robot grid");
        p.inventoryMenu.removed(p);h.assertTrue(p.getInventory().countItem(GadgetRegistry.MINI_DORA.get())==1&&p.getInventory().countItem(Items.BLUE_DYE)==1,"Closing an automatically populated grid safely returns the original once");h.succeed();
    }
}
