package dev.xiaoye.doraemon.test;

import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.compat.*;
import dev.xiaoye.doraemon.gourmet.*;
import dev.xiaoye.doraemon.registry.GadgetRegistry;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.gametest.*;
import net.minecraftforge.registries.ForgeRegistries;
import java.util.*;
import java.util.function.Consumer;

@GameTestHolder(DoraemonGadgets.MOD_ID)
@PrefixGameTestTemplate(false)
public final class GourmetTableclothGameTests {
    private static final ResourceLocation BEEF=ResourceLocation.parse("minecraft:cooked_beef");
    private static final List<io.netty.channel.embedded.EmbeddedChannel> transports=new ArrayList<>();
    @AfterBatch(batch="gourmet") public static void closeTransports(ServerLevel level){for(var c:transports)c.finishAndReleaseAll();transports.clear();}
    private static ItemStack cloth(){return new ItemStack(GadgetRegistry.GOURMET_TABLECLOTH.get());}
    private static BlockPos anchor(GameTestHelper h){return h.absolutePos(new BlockPos(7,2,7));}
    private static ServerPlayer player(GameTestHelper h){
        var p=new ServerPlayer(h.getLevel().getServer(),h.getLevel(),new com.mojang.authlib.GameProfile(UUID.randomUUID(),"gourmet-test"));
        var connection=new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND){
            @Override public void send(net.minecraft.network.protocol.Packet<?> packet){}
            @Override public boolean isConnected(){return true;}
        };
        transports.add(new io.netty.channel.embedded.EmbeddedChannel(connection));
        p.connection=new net.minecraft.server.network.ServerGamePacketListenerImpl(h.getLevel().getServer(),connection,p);
        var a=anchor(h);p.setPos(a.getX()+1,a.getY(),a.getZ()-2);p.setYRot(0);p.setXRot(25);
        p.getAbilities().instabuild=false;p.getInventory().selected=0;p.setItemInHand(InteractionHand.MAIN_HAND,cloth());
        // Reused GameTest worlds may still contain the previous run's fixtures at these coordinates.
        for(var old:h.getLevel().getEntitiesOfClass(GourmetTableclothEntity.class,new AABB(a).inflate(2)))old.remove(Entity.RemovalReason.UNLOADED_TO_CHUNK);
        for(int x=0;x<2;x++)for(int z=0;z<2;z++){
            var pos=a.offset(x,0,z);h.getLevel().setBlockAndUpdate(pos.below(),Blocks.STONE.defaultBlockState());
            for(int y=0;y<4;y++)h.getLevel().setBlockAndUpdate(pos.above(y),Blocks.AIR.defaultBlockState());
        }
        return p;
    }
    private static InteractionResult place(GameTestHelper h,ServerPlayer p){
        var floor=anchor(h).below();return GadgetRegistry.GOURMET_TABLECLOTH.get().useOn(new UseOnContext(p,InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(floor),Direction.UP,floor,false)));
    }
    private static GourmetTableclothEntity table(GameTestHelper h,ServerPlayer p){
        h.assertTrue(place(h,p).consumesAction(),"Placement must succeed");
        var a=anchor(h);return h.getLevel().getEntitiesOfClass(GourmetTableclothEntity.class,new AABB(a).inflate(2),e->!e.isRemoved()).get(0);
    }
    private static String order(GourmetTableclothEntity t,ServerPlayer p,int count){return t.order(p,BEEF,count,t.revision(),GourmetFoodCatalog.get(p.server).revision());}
    private static int count(ServerPlayer p,Item item){return p.getInventory().items.stream().filter(s->s.is(item)).mapToInt(ItemStack::getCount).sum();}
    private static GourmetTableclothEntity savedCopy(GameTestHelper h,GourmetTableclothEntity t,Consumer<CompoundTag> change){
        var tag=t.saveWithoutId(new CompoundTag());change.accept(tag);
        var copy=new GourmetTableclothEntity(GadgetRegistry.GOURMET_TABLECLOTH_ENTITY.get(),h.getLevel());copy.load(tag);return copy;
    }
    @GameTest(template="door_arena",batch="gourmet") public static void finiteBudgetIsNotARepairableBreakingItem(GameTestHelper h){
        ItemStack c=cloth();h.assertTrue(c.getMaxStackSize()==1&&c.getMaxDamage()==256&&GourmetTableclothItem.remaining(c)==256,"Default budget and item properties");
        GourmetTableclothItem.spend(c,256);c.setDamageValue(0);var saved=ItemStack.of(c.save(new CompoundTag()));
        h.assertTrue(!saved.isEmpty()&&GourmetTableclothItem.remaining(saved)==0&&!saved.isDamageableItem(),"Zero budget survives without a repair refill or break");h.succeed();
    }
    @GameTest(template="door_arena",batch="gourmet") public static void placementConsumesOneAndPreservesFloorAndOriginalData(GameTestHelper h){
        var p=player(h);p.getMainHandItem().setHoverName(net.minecraft.network.chat.Component.literal("Picnic"));
        p.getMainHandItem().getOrCreateTag().putString("other_mod:data","kept");GourmetTableclothItem.spend(p.getMainHandItem(),20);
        var t=table(h,p);
        h.assertTrue(p.getMainHandItem().isEmpty()&&t.remaining()==236&&t.freeSlots()==4,"One world owner, correct budget");
        h.assertTrue(t.getBbWidth()==2&&t.original().getTag().getString("other_mod:data").equals("kept"),"Two-block entity and whole original stack");
        for(int x=0;x<2;x++)for(int z=0;z<2;z++)h.assertTrue(h.getLevel().getBlockState(anchor(h).offset(x,-1,z)).is(Blocks.STONE),"Floor unchanged");h.succeed();
    }
    @GameTest(template="door_arena",batch="gourmet") public static void blockedUnsupportedAndOverlappingPlacementsKeepItem(GameTestHelper h){
        var p=player(h);var a=anchor(h);h.getLevel().setBlockAndUpdate(a.east(),Blocks.STONE.defaultBlockState());
        h.assertTrue(!place(h,p).consumesAction()&&p.getMainHandItem().getCount()==1,"Wall blocks placement without spending item");
        h.getLevel().setBlockAndUpdate(a.east(),Blocks.AIR.defaultBlockState());h.getLevel().setBlockAndUpdate(a.below(),Blocks.AIR.defaultBlockState());
        h.assertTrue(!place(h,p).consumesAction(),"Missing corner support blocks placement");h.getLevel().setBlockAndUpdate(a.below(),Blocks.STONE.defaultBlockState());
        table(h,p);p.setItemInHand(InteractionHand.MAIN_HAND,cloth());
        h.assertTrue(!place(h,p).consumesAction()&&p.getMainHandItem().getCount()==1,"Two authoritative cloths cannot overlap");h.succeed();
    }
    @GameTest(template="door_arena",batch="gourmet") public static void oneToFourServingsCostExactlyFourEach(GameTestHelper h){
        var p=player(h);var t=table(h,p);
        for(int amount=1;amount<=4;amount++){
            t=savedCopy(h,t,n->{n.putLong("ReadyAt",0);n.remove("Foods");});int before=t.remaining();
            h.assertTrue(order(t,p,amount).equals("ordered")&&t.remaining()==before-4*amount&&t.freeSlots()==4-amount,"Whole order quantity and exact budget");
            for(int i=0;i<amount;i++)h.assertTrue(t.serving(i).is(Items.COOKED_BEEF)&&t.serving(i).getCount()==1,"One real serving per slot");
        }h.succeed();
    }
    @GameTest(template="door_arena",batch="gourmet") public static void invalidAndPartialOrdersAreAtomic(GameTestHelper h){
        var p=player(h);GourmetTableclothItem.spend(p.getMainHandItem(),248);var t=table(h,p);
        for(int amount:new int[]{0,-1,5,3,Integer.MAX_VALUE})h.assertTrue(!order(t,p,amount).equals("ordered")&&t.remaining()==8&&t.freeSlots()==4,"Invalid/insufficient order must not partially commit");
        h.assertTrue(t.order(p,ResourceLocation.parse("minecraft:diamond"),1,t.revision(),GourmetFoodCatalog.get(p.server).revision()).equals("food"),"Unlisted registry ID rejected");
        h.assertTrue(order(t,p,2).equals("ordered")&&t.remaining()==0&&t.freeSlots()==2,"Final exact affordable order succeeds");h.succeed();
    }
    @GameTest(template="door_arena",batch="gourmet") public static void occupiedSlotsRejectEntireOversizedOrder(GameTestHelper h){
        var p=player(h);var t=table(h,p);order(t,p,3);var copy=savedCopy(h,t,n->n.putLong("ReadyAt",0));
        h.assertTrue(order(copy,p,2).equals("full")&&copy.remaining()==244&&copy.freeSlots()==1,"Insufficient places cannot cause partial fulfilment");h.succeed();
    }
    @GameTest(template="door_arena",batch="gourmet",timeoutTicks=90) public static void sharedCooldownReallyLastsFortyTicksAndAllowsCollection(GameTestHelper h){
        var p=player(h);var q=player(h);q.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);var t=table(h,p);
        h.assertTrue(order(t,p,1).equals("ordered")&&order(t,q,1).equals("cooldown"),"Another player shares the same cooldown");
        h.assertTrue(t.take(q,0).equals("taken"),"Collection works during cooldown");
        h.runAtTickTime(39,()->h.assertTrue(order(t,q,1).equals("cooldown"),"Cooldown cannot end early"));
        h.runAtTickTime(40,()->{h.assertTrue(order(t,q,1).equals("ordered"),"Exactly forty ticks permits another order");h.succeed();});
    }
    @GameTest(template="door_arena",batch="gourmet") public static void twoPlayersCannotSpendTheLastFourTwice(GameTestHelper h){
        var p=player(h);var q=player(h);GourmetTableclothItem.spend(p.getMainHandItem(),252);var t=table(h,p);
        int seen=t.revision(),catalog=GourmetFoodCatalog.get(p.server).revision();
        String first=t.order(p,BEEF,1,seen,catalog),second=t.order(q,BEEF,1,seen,catalog);
        h.assertTrue(first.equals("ordered")&&!second.equals("ordered")&&t.remaining()==0&&t.freeSlots()==3,"One ordered meal survives at exhausted durability");
        h.assertTrue(t.take(q,0).equals("taken")&&t.freeSlots()==4,"Last serving remains collectible");h.succeed();
    }
    @GameTest(template="door_arena",batch="gourmet") public static void simultaneousCollectorsOnlyReceiveOneServing(GameTestHelper h){
        var p=player(h);var q=player(h);q.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);var t=table(h,p);order(t,p,1);
        h.assertTrue(t.take(p,0).equals("taken")&&t.take(q,0).equals("empty"),"Only one main-thread transfer");
        h.assertTrue(count(p,Items.COOKED_BEEF)+count(q,Items.COOKED_BEEF)==1&&t.freeSlots()==4,"No duplicate stack or loose drop");h.succeed();
    }
    @GameTest(template="door_arena",batch="gourmet") public static void fullInventoryDoesNotDropOrConsumeFood(GameTestHelper h){
        var p=player(h);var t=table(h,p);order(t,p,1);for(int i=0;i<36;i++)p.getInventory().setItem(i,new ItemStack(Items.COBBLESTONE,64));
        h.assertTrue(t.take(p,0).equals("inventory")&&t.freeSlots()==3,"Full inventory preserves table serving");
        h.assertTrue(h.getLevel().getEntitiesOfClass(ItemEntity.class,t.getBoundingBox().inflate(2)).isEmpty(),"Normal food is never a world drop");h.succeed();
    }
    @GameTest(template="door_arena",batch="gourmet") public static void recoveryRejectsFoodAndReturnsExactlyOneExhaustedOriginal(GameTestHelper h){
        var p=player(h);GourmetTableclothItem.spend(p.getMainHandItem(),252);var t=table(h,p);order(t,p,1);
        h.assertTrue(t.recover(p).equals("occupied")&&!t.isRemoved(),"Nonempty table cannot be packed");t.take(p,0);
        h.assertTrue(t.recover(p).equals("recovered")&&t.isRemoved()&&count(p,GadgetRegistry.GOURMET_TABLECLOTH.get())==1,"Exactly one exhausted original returned");
        h.assertTrue(t.recover(p).equals("blocked")&&count(p,GadgetRegistry.GOURMET_TABLECLOTH.get())==1,"Repeated recovery does nothing");
        var c=p.getInventory().items.stream().filter(s->s.is(GadgetRegistry.GOURMET_TABLECLOTH.get())).findFirst().orElseThrow();
        h.assertTrue(GourmetTableclothItem.remaining(c)==0,"Packing does not refill budget");h.succeed();
    }
    @GameTest(template="door_arena",batch="gourmet") public static void saveAndUnloadKeepUuidOriginalFoodAndCooldown(GameTestHelper h){
        var p=player(h);var t=table(h,p);order(t,p,4);var copy=savedCopy(h,t,n->{});
        t.remove(Entity.RemovalReason.UNLOADED_TO_CHUNK);
        h.assertTrue(copy.getUUID().equals(t.getUUID())&&copy.remaining()==240&&copy.freeSlots()==0&&copy.cooldown()==40,"Saved identity, original stack, four foods and cooldown");
        h.assertTrue(h.getLevel().getEntitiesOfClass(ItemEntity.class,t.getBoundingBox().inflate(2)).isEmpty(),"Unload is not a destruction transaction");h.succeed();
    }
    @GameTest(template="door_arena",batch="gourmet") public static void missingFoodModIsPreservedAsRawNbt(GameTestHelper h){
        var p=player(h);var t=table(h,p);order(t,p,1);var missing=savedCopy(h,t,n->n.getList("Foods",Tag.TAG_COMPOUND).getCompound(0).putString("id","missing_food_mod:lost_meal"));
        h.assertTrue(missing.occupied(0)&&missing.serving(0).is(Items.BARRIER)&&missing.take(p,0).equals("missing"),"Missing food cannot become empty or another item");
        var saved=missing.saveWithoutId(new CompoundTag());
        h.assertTrue(saved.getList("Foods",Tag.TAG_COMPOUND).getCompound(0).getString("id").equals("missing_food_mod:lost_meal")&&missing.recover(p).equals("occupied"),"Unknown raw serving persists and prevents ordinary recovery");h.succeed();
    }
    @GameTest(template="door_arena",batch="gourmet") public static void forcedRemovalPacksInventoryOnceAndReplacesWithoutRefill(GameTestHelper h){
        var p=player(h);var t=table(h,p);order(t,p,2);t.remove(Entity.RemovalReason.DISCARDED);t.remove(Entity.RemovalReason.KILLED);
        var drops=h.getLevel().getEntitiesOfClass(ItemEntity.class,t.getBoundingBox().inflate(2));
        h.assertTrue(drops.size()==1&&drops.get(0).getItem().is(GadgetRegistry.GOURMET_TABLECLOTH.get()),"One sealed original, no loose duplicate meals");
        ItemStack returned=drops.get(0).getItem();p.setItemInHand(InteractionHand.MAIN_HAND,returned);drops.get(0).discard();
        var restored=table(h,p);h.assertTrue(restored.remaining()==248&&restored.freeSlots()==2&&restored.cooldown()==40,"Emergency stack restores meals, budget and cooldown");h.succeed();
    }
    @GameTest(template="door_arena",batch="gourmet") public static void nativeDamageExplosionAndSupportLossCannotEraseInventory(GameTestHelper h){
        var p=player(h);var t=table(h,p);order(t,p,1);
        t.hurt(h.getLevel().damageSources().explosion(null,null),100);h.getLevel().setBlockAndUpdate(anchor(h).below(),Blocks.AIR.defaultBlockState());
        var copy=savedCopy(h,t,n->n.putLong("ReadyAt",0));
        h.assertTrue(!t.isRemoved()&&copy.occupied(0)&&order(copy,p,1).equals("support"),"Unsafe ground blocks orders but preserves inventory");
        h.assertTrue(copy.take(p,0).equals("taken"),"Food remains recoverable after support removal");h.succeed();
    }
    @GameTest(template="door_arena",batch="gourmet") public static void menuSessionReplayOldRevisionAndReadonlySlotsAreSafe(GameTestHelper h){
        var p=player(h);var t=table(h,p);var menu=new GourmetTableclothMenu(17,p.getInventory(),t,UUID.randomUUID());p.containerMenu=menu;menu.broadcastChanges();
        h.assertTrue(menu.request(p,t.getUUID(),UUID.randomUUID(),1,t.revision(),menu.catalogRevision(),BEEF,1).equals("blocked"),"Wrong session rejected");
        int seen=t.revision();h.assertTrue(menu.request(p,t.getUUID(),menu.session(),1,seen,menu.catalogRevision(),BEEF,1).equals("ordered"),"First authenticated menu request");
        h.assertTrue(menu.request(p,t.getUUID(),menu.session(),1,t.revision(),menu.catalogRevision(),BEEF,1).equals("stale"),"Sequence replay rejected even with new revision");
        h.assertTrue(menu.request(p,t.getUUID(),menu.session(),2,seen,menu.catalogRevision(),BEEF,1).equals("stale"),"Old entity revision rejected");
        menu.clicked(0,0,ClickType.PICKUP,p);h.assertTrue(menu.quickMoveStack(p,0).isEmpty()&&t.freeSlots()==3&&count(p,Items.COOKED_BEEF)==0,"Display slots cannot transfer through vanilla packets");h.succeed();
    }
    @GameTest(template="door_arena",batch="gourmet") public static void distantSpectatorAndPermissionVetoOrdersDoNothing(GameTestHelper h){
        var p=player(h);var t=table(h,p);Consumer<CompatAccessEvent> deny=e->{if(e.getAction()==CompatAccessEvent.Action.TABLECLOTH)e.setCanceled(true);};
        MinecraftForge.EVENT_BUS.addListener(deny);
        try{h.assertTrue(order(t,p,1).equals("blocked")&&t.remaining()==256&&t.freeSlots()==4,"Protection veto must precede all mutations");}finally{MinecraftForge.EVENT_BUS.unregister(deny);}
        p.setPos(p.getX()+20,p.getY(),p.getZ());h.assertTrue(order(t,p,1).equals("blocked")&&t.remaining()==256,"Distant request rejected");h.succeed();
    }
    @GameTest(template="door_arena",batch="gourmet") public static void standardFoodCakeAndDefaultRareFiltersAreApplied(GameTestHelper h){
        var server=h.getLevel().getServer();
        for(var item:List.of(Items.COOKED_BEEF,Items.BREAD,Items.APPLE,Items.CAKE,Items.MUSHROOM_STEW))
            h.assertTrue(GourmetFoodCatalog.permits(server,ForgeRegistries.ITEMS.getKey(item)),"Ordinary foods, container food and placed cake must be present: "+item);
        for(var item:List.of(Items.GOLDEN_APPLE,Items.ENCHANTED_GOLDEN_APPLE,Items.CHORUS_FRUIT,Items.SUSPICIOUS_STEW,Items.DIAMOND))
            h.assertTrue(!GourmetFoodCatalog.permits(server,ForgeRegistries.ITEMS.getKey(item)),"Special or nonfood must be absent: "+item);h.succeed();
    }
    @GameTest(template="door_arena",batch="gourmet") public static void farmersDelightUsesActualOptionalRegistryWhenInstalled(GameTestHelper h){
        if(net.minecraftforge.fml.ModList.get().isLoaded("farmersdelight")) {
            for(String name:List.of("tomato","cabbage","cooked_rice","beef_stew")) {
                var id=ResourceLocation.parse("farmersdelight:"+name);
                h.assertTrue(ForgeRegistries.ITEMS.containsKey(id)&&GourmetFoodCatalog.permits(h.getLevel().getServer(),id),"Actual optional food is available: "+id);
                h.assertTrue(GourmetFoodCatalog.create(h.getLevel().getServer(),id).getItem()==ForgeRegistries.ITEMS.getValue(id),"Actual third-party stack, no substitute");
            }
        }h.succeed();
    }
    @GameTest(template="door_arena",batch="gourmet") public static void exactLuxuryFeastRecipeIsRegistered(GameTestHelper h){
        var recipe=h.getLevel().getRecipeManager().byKey(ResourceLocation.parse("doraemon_gadgets:gourmet_tablecloth")).orElseThrow();
        var menu=new CraftingMenu(2,player(h).getInventory());var grid=new TransientCraftingContainer(menu,3,3);
        Item[] items={Items.RED_CARPET,Items.GOLDEN_APPLE,Items.BLUE_CARPET,Items.GOLD_INGOT,GadgetRegistry.FUTURE_TECHNOLOGY_CORE.get(),Items.GOLD_INGOT,Items.CAKE,Items.BOWL,Items.PUMPKIN_PIE};
        for(int i=0;i<9;i++)grid.setItem(i,new ItemStack(items[i]));
        h.assertTrue(recipe instanceof ShapedRecipe shaped&&shaped.matches(grid,h.getLevel())&&shaped.assemble(grid,h.getLevel().registryAccess()).is(GadgetRegistry.GOURMET_TABLECLOTH.get()),"The fixed 3x3 luxury recipe, one real cloth");h.succeed();
    }
    @GameTest(template="door_arena",batch="gourmet",timeoutTicks=750) public static void allSixtyFourRealServingsAreAvailableBeforeExhaustion(GameTestHelper h){
        var p=player(h);var t=table(h,p);
        for(int batch=0;batch<16;batch++){
            final int index=batch;h.runAtTickTime(batch*41L+1,()->{
                h.assertTrue(order(t,p,4).equals("ordered"),"All sixteen four-serving orders must succeed: "+index);
                for(int slot=0;slot<4;slot++)h.assertTrue(t.take(p,slot).equals("taken"),"Actual serving transfers into inventory");
                if(index==15){h.assertTrue(t.remaining()==0&&count(p,Items.COOKED_BEEF)==64&&!t.isRemoved(),"Exactly 64 real units, no lost final serving");h.succeed();}
            });
        }
    }
    @GameTest(template="door_arena",batch="gourmet") public static void canceledPlacementAndMutatedHandNeverCreateAnExtraOriginal(GameTestHelper h){
        var p=player(h);
        Consumer<net.minecraftforge.event.entity.EntityJoinLevelEvent> cancel=e->{if(e.getEntity() instanceof GourmetTableclothEntity)e.setCanceled(true);};
        MinecraftForge.EVENT_BUS.addListener(cancel);
        try{h.assertTrue(!place(h,p).consumesAction()&&p.getMainHandItem().getCount()==1,"Canceled spawn keeps the held original");}
        finally{MinecraftForge.EVENT_BUS.unregister(cancel);}
        Consumer<net.minecraftforge.event.entity.EntityJoinLevelEvent> mutate=e->{if(e.getEntity() instanceof GourmetTableclothEntity)p.getMainHandItem().getOrCreateTag().putBoolean("changed_during_join",true);};
        MinecraftForge.EVENT_BUS.addListener(mutate);
        try{h.assertTrue(!place(h,p).consumesAction()&&p.getMainHandItem().getCount()==1,"Changed hand aborts ownership transfer");}
        finally{MinecraftForge.EVENT_BUS.unregister(mutate);}
        h.assertTrue(h.getLevel().getEntitiesOfClass(GourmetTableclothEntity.class,new AABB(anchor(h)).inflate(2),e->!e.isRemoved()).isEmpty(),"No orphan world original");h.succeed();
    }
    @GameTest(template="door_arena",batch="gourmet") public static void canceledReentrantEmergencyDropPreservesTheLiveInventory(GameTestHelper h){
        var p=player(h);var t=table(h,p);order(t,p,2);
        Consumer<net.minecraftforge.event.entity.EntityJoinLevelEvent> cancel=e->{if(e.getEntity() instanceof ItemEntity item&&item.getItem().is(GadgetRegistry.GOURMET_TABLECLOTH.get())){t.discard();e.setCanceled(true);}};
        MinecraftForge.EVENT_BUS.addListener(cancel);
        try{t.discard();h.assertTrue(!t.isRemoved()&&t.remaining()==248&&t.freeSlots()==2,"Canceled recursive drop rolls back removal");}
        finally{MinecraftForge.EVENT_BUS.unregister(cancel);}
        h.assertTrue(t.take(p,0).equals("taken")&&t.take(p,1).equals("taken"),"The original inventory stays accessible");h.succeed();
    }
    @GameTest(template="door_arena",batch="gourmet") public static void ordinaryRecoveryAndReplacementPreserveTheSharedCooldown(GameTestHelper h){
        var p=player(h);var t=table(h,p);order(t,p,1);t.take(p,0);t.recover(p);
        int index=-1;for(int i=0;i<36;i++)if(p.getInventory().getItem(i).is(GadgetRegistry.GOURMET_TABLECLOTH.get()))index=i;
        p.getInventory().selected=index;var again=table(h,p);
        h.assertTrue(again.remaining()==252&&again.cooldown()==40&&order(again,p,1).equals("cooldown"),"Packing and replacing cannot bypass the shared cooldown");h.succeed();
    }
    @GameTest(template="door_arena",batch="gourmet") public static void orientedFoodHitRegionsMatchAllFourRenderedPositions(GameTestHelper h){
        var p=player(h);var t=table(h,p);
        for(float yaw:new float[]{0,90,180,270}){t.setYRot(yaw);double angle=Math.toRadians(yaw);
            for(int slot=0;slot<4;slot++){double x=slot%2==0?-.5:.5,z=slot/2==0?-.5:.5;
                var world=t.position().add(x*Math.cos(angle)-z*Math.sin(angle),.3,x*Math.sin(angle)+z*Math.cos(angle));
                h.assertTrue(t.plateAt(world)==slot,"Facing must not swap the clicked food slot");}
            h.assertTrue(t.plateAt(t.position())==-1,"Clear fabric opens the menu instead of taking food");
        }h.succeed();
    }
    @GameTest(template="door_arena",batch="gourmet") public static void actualServerViewRayCollectsEveryVisibleServingWithoutTrustingClientHit(GameTestHelper h){
        var p=player(h);var t=table(h,p);order(t,p,4);
        for(int slot=0;slot<4;slot++){
            Vec3 target=t.position().add(slot%2==0?-.5:.5,.12,slot/2==0?-.5:.5),view=target.subtract(p.getEyePosition());
            p.setYRot((float)Math.toDegrees(Math.atan2(-view.x,view.z)));p.setXRot((float)-Math.toDegrees(Math.atan2(view.y,Math.sqrt(view.x*view.x+view.z*view.z))));
            t.interactAt(p,new Vec3(999999,0,999999),InteractionHand.MAIN_HAND);
            h.assertTrue(!t.occupied(slot)&&count(p,Items.COOKED_BEEF)==slot+1,"The server ray selects visible food: slot="+slot+" occupied="+t.occupied(slot)+" collected="+count(p,Items.COOKED_BEEF)+" eye="+p.getEyePosition()+" view="+p.getViewVector(1)+" yaw="+t.getYRot());
        }h.succeed();
    }
    @GameTest(template="door_arena",batch="gourmet") public static void reopeningRecoveryAndFailedRequestsCannotReviveDelayedOrders(GameTestHelper h){
        var p=player(h);var t=table(h,p);var old=new GourmetTableclothMenu(12,p.getInventory(),t,UUID.randomUUID());p.containerMenu=old;old.broadcastChanges();
        var fresh=new GourmetTableclothMenu(12,p.getInventory(),t,UUID.randomUUID());p.containerMenu=fresh;fresh.broadcastChanges();
        h.assertTrue(old.request(p,t.getUUID(),old.session(),1,t.revision(),old.catalogRevision(),BEEF,1).equals("blocked"),"Reused container ID cannot revive an old session");
        h.assertTrue(fresh.request(p,t.getUUID(),fresh.session(),1,t.revision(),fresh.catalogRevision(),BEEF,5).equals("quantity"),"Invalid first request consumes its sequence");
        h.assertTrue(fresh.request(p,t.getUUID(),fresh.session(),1,t.revision(),fresh.catalogRevision(),BEEF,1).equals("stale"),"Corrected replay cannot become a new order");
        t.recover(p);h.assertTrue(fresh.request(p,t.getUUID(),fresh.session(),2,t.revision(),fresh.catalogRevision(),BEEF,1).equals("blocked"),"Recovered original invalidates every request");h.succeed();
    }
    @GameTest(template="door_arena",batch="gourmetRules") public static void reloadRulesEnforceDenyThenExplicitAllowThenAutomaticDiscovery(GameTestHelper h)throws Exception{
        var field=GourmetFoodCatalog.class.getDeclaredField("rules");field.setAccessible(true);var original=field.get(null);
        var invalidate=GourmetFoodCatalog.class.getDeclaredMethod("invalidate");invalidate.setAccessible(true);
        var apply=GourmetFoodCatalog.class.getDeclaredMethod("apply",Map.class,net.minecraft.server.packs.resources.ResourceManager.class,net.minecraft.util.profiling.ProfilerFiller.class);apply.setAccessible(true);
        var server=h.getLevel().getServer();int previous=GourmetFoodCatalog.get(server).revision();
        var json=com.google.gson.JsonParser.parseString("{\"allow\":[\"minecraft:apple\",\"minecraft:honey_bottle\"],\"deny\":[\"minecraft:apple\"],\"deny_tags\":[\"minecraft:fox_food\"]}");
        try{
            apply.invoke(new GourmetFoodCatalog(),Map.of(ResourceLocation.parse("doraemon_gadgets:test"),json),server.getResourceManager(),net.minecraft.util.profiling.InactiveProfiler.INSTANCE);
            h.assertTrue(GourmetFoodCatalog.get(server).revision()!=previous&&!GourmetFoodCatalog.permits(server,ResourceLocation.parse("minecraft:apple")),"Reload changes version and explicit denial wins over allow");
            h.assertTrue(GourmetFoodCatalog.permits(server,ResourceLocation.parse("minecraft:honey_bottle")),"An explicit operator rule can opt in an unusual food");
            h.assertTrue(!GourmetFoodCatalog.permits(server,ResourceLocation.parse("minecraft:sweet_berries")),"Real vanilla tag exclusion is applied");
            h.assertTrue(GourmetFoodCatalog.permits(server,BEEF),"Unchanged standard food remains automatically discovered");
        }finally{field.set(null,original);invalidate.invoke(null);}h.succeed();
    }
    @GameTest(template="door_arena",batch="gourmet",timeoutTicks=160) public static void realWorldSaveKeepsTheOriginalAndFourSlotInventoryAcrossRestart(GameTestHelper h){
        var level=h.getLevel();var at=new BlockPos(12000,100,12000);var uuid=UUID.fromString("a8a9c8ca-9859-46fc-89f1-baf16c702662");
        level.setChunkForced(at.getX()>>4,at.getZ()>>4,true);level.getChunkAt(at);
        Runnable verify=()->{
            h.assertTrue(level.getEntity(uuid) instanceof GourmetTableclothEntity,"Persisted table UUID has not loaded from entity storage");
            var stored=(GourmetTableclothEntity)level.getEntity(uuid);
            h.assertTrue(stored.remaining()==248&&stored.freeSlots()==2&&stored.serving(0).is(Items.COOKED_BEEF)&&stored.serving(1).getCount()==1,"Actual world retains budget and real servings");
            h.assertTrue(stored.original().getTag().getString("external:kept").equals("picnic-save"),"Original external NBT survives world persistence");
        };
        // Chunk block readiness and asynchronous entity storage readiness are separate on a real restart.
        if(Boolean.getBoolean("doraemon.compat.expectExisting")){h.succeedWhen(verify);return;}
        h.runAfterDelay(40,()->{
            var existing=level.getEntity(uuid);
            if(existing==null){
                var p=player(h);p.getMainHandItem().getOrCreateTag().putString("external:kept","picnic-save");var table=table(h,p);order(table,p,2);
                var tag=table.saveWithoutId(new CompoundTag());table.remove(Entity.RemovalReason.UNLOADED_TO_CHUNK);
                tag.putUUID("UUID",uuid);tag.put("Anchor",NbtUtils.writeBlockPos(at));
                var pos=new ListTag();pos.add(DoubleTag.valueOf(at.getX()+1));pos.add(DoubleTag.valueOf(at.getY()+.01));pos.add(DoubleTag.valueOf(at.getZ()+1));tag.put("Pos",pos);
                var restored=new GourmetTableclothEntity(GadgetRegistry.GOURMET_TABLECLOTH_ENTITY.get(),level);restored.load(tag);
                h.assertTrue(level.addFreshEntity(restored),"Persistent original enters real entity storage");existing=restored;
            }
            h.succeedWhen(verify);
        });
    }
}
