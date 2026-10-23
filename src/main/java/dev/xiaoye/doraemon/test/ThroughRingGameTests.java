package dev.xiaoye.doraemon.test;

import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.registry.GadgetRegistry;
import dev.xiaoye.doraemon.throughring.*;
import dev.xiaoye.doraemon.takecopter.*;
import dev.xiaoye.doraemon.network.RingNetwork;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.*;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.gametest.*;
import java.util.*;

@GameTestHolder(DoraemonGadgets.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ThroughRingGameTests {
    @AfterBatch(batch="defaultBatch") public static void clearTransientTestDrops(net.minecraft.server.level.ServerLevel level) {
        if(!(level.getServer() instanceof GameTestServer))return;
        // Loot assertions have finished. Do not persist their loose drops into the next test run;
        // SavedData and permanent restart fixtures deliberately remain intact.
        var drops=new ArrayList<ItemEntity>();
        for(var entity:level.getAllEntities())if(entity instanceof ItemEntity item)drops.add(item);
        drops.forEach(ItemEntity::discard);
    }
    private static final class TestPlayer extends ServerPlayer {
        String message="";
        RingNetwork.Snapshot settings;
        TestPlayer(GameTestHelper h) {
            super(h.getLevel().getServer(),h.getLevel(),new com.mojang.authlib.GameProfile(UUID.randomUUID(),"ring-tester"));
            connection=new ServerGamePacketListenerImpl(server,new Connection(PacketFlow.SERVERBOUND) {
                @Override public void send(Packet<?> packet) {
                    if(packet instanceof net.minecraft.network.protocol.game.ClientboundCustomPayloadPacket payload&&payload.getIdentifier().getPath().equals("main")) {
                        var b=new net.minecraft.network.FriendlyByteBuf(payload.getData().duplicate());
                        if(b.readVarInt()==6)settings=new RingNetwork.Snapshot(b.readUUID(),b.readInt(),b.readBoolean(),b.readBoolean());
                    }
                }
            },this);
            getAbilities().mayBuild=true;
        }
        @Override public void displayClientMessage(net.minecraft.network.chat.Component c,boolean bar) {message=c.getString();}
    }
    private static BlockPos pos(GameTestHelper h,int x,int y,int z) {return h.absolutePos(new BlockPos(x,y,z));}
    private static TunnelEnd wall(GameTestHelper h,int thickness) {
        for(BlockPos p:BlockPos.betweenClosed(pos(h,5,1,3),pos(h,4+thickness,8,9)))h.getLevel().setBlockAndUpdate(p,Blocks.STONE.defaultBlockState());
        var p=pos(h,5,3,6);return new TunnelEnd(new Vec3(p.getX(),p.getY()+.9,p.getZ()+.5),Direction.WEST);
    }
    private static TunnelEnd floor(GameTestHelper h,int thickness) {
        for(BlockPos p:BlockPos.betweenClosed(pos(h,3,7-thickness,3),pos(h,9,6,9)))h.getLevel().setBlockAndUpdate(p,Blocks.STONE.defaultBlockState());
        return new TunnelEnd(Vec3.atLowerCornerOf(pos(h,6,7,6)).add(.5,0,.5),Direction.UP);
    }
    private static List<ItemEntity> drops(GameTestHelper h) {
        return h.getLevel().getEntitiesOfClass(ItemEntity.class,new AABB(pos(h,0,0,0),pos(h,28,12,14))).stream().filter(e->e.getItem().is(GadgetRegistry.THROUGH_RING.get())).toList();
    }
    private static RingEndpoint endpoint(GameTestHelper h,TunnelData.Tunnel t,boolean side) {return (RingEndpoint)h.getLevel().getEntity(t.entityId(side));}
    private static TunnelData.Tunnel place(GameTestHelper h,TestPlayer p,TunnelEnd a) {
        var t=TunnelService.place(p,a,GadgetRegistry.THROUGH_RING.get().getDefaultInstance());h.assertTrue(t!=null,"Placement failed: "+p.message);return t;
    }
    private static void touch(TestPlayer p,TunnelEnd a) {
        var feet=TunnelSafety.exitPosition(a,p.getBoundingBox(),Vec3.ZERO).subtract(a.n().scale(TunnelTuning.EXIT_GAP));p.setPos(feet);
    }
    @GameTest(template="ring_arena") public static void finalDurabilityCrossingCompletesAndRetiresBothEndsWithoutRefund(GameTestHelper h) {
        var p=new TestPlayer(h);var t=place(h,p,wall(h,1));t.item().setDamageValue(255);
        int first=endpoint(h,t,false).getId(),second=endpoint(h,t,true).getId();
        touch(p,t.a());p.setDeltaMovement(.56,0,0);
        h.assertTrue(TunnelService.travel(p,first,new Vec3(.56,0,0)),"The final crossing must complete before breakage");
        h.assertTrue(p.getX()>t.b().center().x&&TunnelData.get(h.getLevel()).find(t.id())==null,"Final traversal failed or left an active tunnel");
        h.assertTrue((h.getLevel().getEntity(first)==null||h.getLevel().getEntity(first).isRemoved())
                &&(h.getLevel().getEntity(second)==null||h.getLevel().getEntity(second).isRemoved()),"Both broken endpoints must retire");
        TunnelService.dismantle(h.getLevel(),t.id(),t.a(),p);
        h.assertTrue(drops(h).isEmpty(),"A broken tunnel cannot refund a ring");h.succeed();
    }
    @GameTest(template="ring_arena") public static void ringWearDiscountAndRecoveryPreserveTheOneSavedStack(GameTestHelper h) {
        var p=new TestPlayer(h);var t=place(h,p,wall(h,1));t.item().setDamageValue(10);
        t.item().getOrCreateTag().putString("other_mod:marker","preserved");
        p.setItemSlot(EquipmentSlot.HEAD,new ItemStack(GadgetRegistry.DORAEMON_HOOD.get()));
        p.setItemSlot(EquipmentSlot.CHEST,new ItemStack(GadgetRegistry.DORAEMON_CHESTPLATE.get()));
        p.setItemSlot(EquipmentSlot.LEGS,new ItemStack(GadgetRegistry.DORAEMON_LEGGINGS.get()));
        p.setItemSlot(EquipmentSlot.FEET,new ItemStack(GadgetRegistry.DORAEMON_BOOTS.get()));
        touch(p,t.a());h.assertTrue(TunnelService.travel(p,endpoint(h,t,false).getId(),new Vec3(.56,0,0)),"Discounted crossing rejected");
        h.assertTrue(t.item().getDamageValue()==10,"One discounted crossing is half a point");
        var q=new TestPlayer(h);touch(q,t.b());
        h.assertTrue(TunnelService.travel(q,endpoint(h,t,true).getId(),new Vec3(-.56,0,0)),"Return crossing rejected");
        h.assertTrue(t.item().getDamageValue()==11,"The actual traveler controls the discount");
        var saved=t.item().save(new CompoundTag());
        var loaded=TunnelData.load(TunnelData.get(h.getLevel()).save(new CompoundTag())).find(t.id());
        h.assertTrue(loaded!=null&&saved.equals(loaded.item().save(new CompoundTag())),"Wear and fractional cost did not persist");
        TunnelService.dismantle(h.getLevel(),t.id(),t.b(),q);
        h.assertTrue(drops(h).size()==1&&saved.equals(drops(h).get(0).getItem().save(new CompoundTag())),"Recovery lost wear or duplicated the ring");h.succeed();
    }
    @GameTest(template="ring_arena") public static void rejectedOrCreativeCrossingsDoNotWearTheRing(GameTestHelper h) {
        var p=new TestPlayer(h);var t=place(h,p,wall(h,1));t.item().setDamageValue(255);
        var saved=t.item().save(new CompoundTag());
        h.assertTrue(!TunnelService.travel(p,-1,new Vec3(.56,0,0))&&saved.equals(t.item().save(new CompoundTag())),"Rejected crossing consumed durability");
        p.getAbilities().instabuild=true;touch(p,t.a());
        h.assertTrue(TunnelService.travel(p,endpoint(h,t,false).getId(),new Vec3(.56,0,0))
                &&saved.equals(t.item().save(new CompoundTag()))&&TunnelData.get(h.getLevel()).find(t.id())!=null,"Creative crossing wore or destroyed the ring");
        TunnelService.dismantle(h.getLevel(),t.id(),t.a(),p);h.succeed();
    }
    @GameTest(template="ring_arena") public static void wallThinThickAndBidirectional(GameTestHelper h) {
        var p=new TestPlayer(h);var a=wall(h,3);var t=place(h,p,a);h.assertTrue(t.length()==3,"Wrong wall thickness");
        touch(p,a);p.setDeltaMovement(.56,.12,0);
        h.assertTrue(TunnelService.travel(p,endpoint(h,t,false).getId(),new Vec3(.56,0,0)),"Forward crossing rejected");
        h.assertTrue(p.getX()>t.b().center().x&&h.getLevel().noCollision(p,p.getBoundingBox()),"Unsafe wall exit");
        h.assertTrue(p.getDeltaMovement().distanceTo(new Vec3(.56,.12,0))<1e-8,"Velocity lost/rotated");
        var q=new TestPlayer(h);touch(q,t.b());
        h.assertTrue(TunnelService.travel(q,endpoint(h,t,true).getId(),new Vec3(-.56,0,0)),"Reverse crossing rejected");
        h.assertTrue(q.getX()<a.center().x,"Reverse exit wrong side");
        TunnelService.dismantle(h.getLevel(),t.id(),t.a(),p);h.succeed();
    }
    @GameTest(template="ring_arena") public static void bothBreakSidesOneItemAndStaleEntities(GameTestHelper h) {
        var p=new TestPlayer(h);var a=wall(h,1);
        for(boolean side:new boolean[]{false,true}) {
            var t=place(h,p,a);var e=endpoint(h,t,side);touch(p,t.end(side));
            var stale=new RingEndpoint(GadgetRegistry.RING_ENDPOINT.get(),h.getLevel());stale.configure(t,!side);
            e.hurt(h.getLevel().damageSources().playerAttack(p),1);
            TunnelService.dismantle(h.getLevel(),t.id(),t.end(!side),p);
            stale.tick();
            h.assertTrue(stale.isRemoved()&&endpoint(h,t,false)==null&&endpoint(h,t,true)==null,"Stale endpoint survived retirement");
            var items=drops(h);h.assertTrue(items.size()==1&&items.get(0).getItem().getCount()==1,"Refund duplicated or missing");
            h.assertTrue(t.end(side).distance(items.get(0).position())>0,"Drop on wrong side");items.forEach(ItemEntity::discard);
        }
        h.succeed();
    }
    @GameTest(template="ring_arena") public static void floorCeilingRoundTripAndRecovery(GameTestHelper h) {
        var p=new TestPlayer(h);var a=floor(h,3);var t=place(h,p,a);
        h.assertTrue(t.b().normal()==Direction.DOWN&&t.length()==3,"Floor did not create ceiling endpoint");
        touch(p,a);p.setDeltaMovement(0,-.5,0);p.fallDistance=5;
        h.assertTrue(TunnelService.travel(p,endpoint(h,t,false).getId(),new Vec3(0,-.5,0)),"Floor entry rejected");
        h.assertTrue(p.getBoundingBox().maxY<t.b().center().y&&p.getDeltaMovement().y==-.5&&p.fallDistance==5,"Floor exit/velocity/fall distance changed");
        var q=new TestPlayer(h);touch(q,t.b());q.setDeltaMovement(0,.42,0);
        h.assertTrue(TunnelService.travel(q,endpoint(h,t,true).getId(),new Vec3(0,.42,0)),"Ceiling return jump rejected");
        h.assertTrue(q.getY()>a.center().y&&q.getDeltaMovement().y==.42,"Ceiling velocity sign wrong");
        touch(p,t.b());endpoint(h,t,true).hurt(h.getLevel().damageSources().playerAttack(p),1);
        h.assertTrue(drops(h).size()==1&&drops(h).get(0).getY()<t.b().center().y,"Ceiling refund wrong");
        drops(h).forEach(ItemEntity::discard);t=place(h,q,a);touch(q,a);endpoint(h,t,false).hurt(h.getLevel().damageSources().playerAttack(q),1);
        h.assertTrue(drops(h).size()==1&&drops(h).get(0).getY()>a.center().y,"Floor refund wrong");h.succeed();
    }
    @GameTest(template="ring_arena") public static void entirePathBedrockAndMaximumThickness(GameTestHelper h) {
        var a=wall(h,17);
        h.assertTrue("distance".equals(TunnelSafety.search(h.getLevel(),a).error()),"17-block wall accepted");
        for(BlockPos p:BlockPos.betweenClosed(pos(h,21,1,3),pos(h,21,8,9)))h.getLevel().removeBlock(p,false);
        h.assertTrue(TunnelSafety.search(h.getLevel(),a).length()==16,"16-block boundary rejected");
        h.getLevel().setBlockAndUpdate(pos(h,12,4,6),Blocks.BEDROCK.defaultBlockState());
        h.assertTrue("bedrock".equals(TunnelSafety.search(h.getLevel(),a).error()),"Middle layer bedrock bypassed");h.succeed();
    }
    @GameTest(template="ring_arena") public static void floorAndWorldBottomBedrock(GameTestHelper h) {
        var a=floor(h,3);h.getLevel().setBlockAndUpdate(pos(h,6,5,6),Blocks.BEDROCK.defaultBlockState());
        h.assertTrue("bedrock".equals(TunnelSafety.search(h.getLevel(),a).error()),"Floor middle bedrock bypassed");
        var bottom=new BlockPos(pos(h,6,1,6).getX(),h.getLevel().getMinBuildHeight(),pos(h,6,1,6).getZ());
        h.getLevel().setBlockAndUpdate(bottom,Blocks.BEDROCK.defaultBlockState());
        var base=new TunnelEnd(Vec3.atLowerCornerOf(bottom).add(.5,1,.5),Direction.UP);
        h.assertTrue("bedrock".equals(TunnelSafety.search(h.getLevel(),base).error()),"World bottom bedrock bypassed");h.succeed();
    }
    @GameTest(template="ring_arena") public static void lateBlockedExitAndLateBedrock(GameTestHelper h) {
        var p=new TestPlayer(h);var a=wall(h,3);var t=place(h,p,a);touch(p,a);var before=p.position();
        h.getLevel().setBlockAndUpdate(pos(h,8,3,6),Blocks.STONE.defaultBlockState());
        h.assertTrue(!TunnelService.travel(p,endpoint(h,t,false).getId(),new Vec3(.3,0,0))&&p.position().equals(before),"Blocked exit teleported player");
        h.assertTrue(TunnelData.get(h.getLevel()).find(t.id())!=null,"Blocked exit lost recoverable tunnel");
        h.getLevel().removeBlock(pos(h,8,3,6),false);h.getLevel().setBlockAndUpdate(pos(h,6,3,6),Blocks.BEDROCK.defaultBlockState());
        h.assertTrue(!TunnelService.travel(p,endpoint(h,t,false).getId(),new Vec3(.3,0,0)),"Late bedrock was ignored");
        endpoint(h,t,false).hurt(h.getLevel().damageSources().playerAttack(p),1);h.assertTrue(drops(h).size()==1,"Blocked tunnel not recoverable");h.succeed();
    }
    @GameTest(template="ring_arena") public static void originalChestRedstoneAndBlocksUnchanged(GameTestHelper h) {
        var p=new TestPlayer(h);var a=wall(h,3);var chest=pos(h,6,3,6);var redstone=pos(h,6,4,6);
        h.getLevel().setBlockAndUpdate(chest,Blocks.CHEST.defaultBlockState());
        ((ChestBlockEntity)h.getLevel().getBlockEntity(chest)).setItem(0,new ItemStack(Items.DIAMOND,23));
        h.getLevel().setBlockAndUpdate(redstone,Blocks.REDSTONE_BLOCK.defaultBlockState());
        var nbt=h.getLevel().getBlockEntity(chest).saveWithFullMetadata();var states=new HashMap<BlockPos,net.minecraft.world.level.block.state.BlockState>();
        for(BlockPos b:BlockPos.betweenClosed(pos(h,5,1,3),pos(h,7,8,9)))states.put(b.immutable(),h.getLevel().getBlockState(b));
        var t=place(h,p,a);touch(p,a);h.assertTrue(TunnelService.travel(p,endpoint(h,t,false).getId(),new Vec3(.4,0,0)),"Chest passage failed");
        TunnelService.dismantle(h.getLevel(),t.id(),t.b(),p);
        h.assertTrue(nbt.equals(h.getLevel().getBlockEntity(chest).saveWithFullMetadata()),"Chest data changed");
        h.assertTrue(states.entrySet().stream().allMatch(e->h.getLevel().getBlockState(e.getKey()).equals(e.getValue())),"Tunnel changed original blocks");h.succeed();
    }
    @GameTest(template="ring_arena") public static void actualCrossingOnlyAndHighSpeed(GameTestHelper h) {
        var p=new TestPlayer(h);var a=wall(h,1);touch(p,a);
        h.assertTrue(TunnelMovement.contactFraction(a,p.getBoundingBox(),Vec3.ZERO)==null,"Stationary proximity triggered");
        h.assertTrue(TunnelMovement.contactFraction(a,p.getBoundingBox(),new Vec3(0,0,.2))==null,"Tangential motion triggered");
        h.assertTrue(TunnelMovement.contactFraction(a,p.getBoundingBox(),new Vec3(-.2,0,0))==null,"Moving away triggered");
        h.assertTrue(TunnelMovement.contactFraction(a,p.getBoundingBox().move(0,0,1),new Vec3(.2,0,0))==null,"Outside circle triggered");
        h.assertTrue(TunnelMovement.contactFraction(a,p.getBoundingBox().move(-2,0,0),new Vec3(3,0,0))!=null,"Swept high speed missed ring");
        h.assertTrue(TunnelMovement.contactFraction(a,p.getBoundingBox(),new Vec3(Double.NaN,0,0))==null,"NaN request accepted");
        var t=place(h,p,a);p.setPos(p.position().add(-2,0,0));p.setDeltaMovement(3,0,0);
        h.assertTrue(TunnelService.travel(p,endpoint(h,t,false).getId(),new Vec3(3,0,0)),"High speed travel failed");
        h.assertTrue(p.getDeltaMovement().x==3,"High speed momentum lost");TunnelService.dismantle(h.getLevel(),t.id(),t.b(),p);h.succeed();
    }
    @GameTest(template="ring_arena") public static void savedDataItemAndEndpointRoundTrip(GameTestHelper h) {
        var p=new TestPlayer(h);var a=wall(h,1);var item=GadgetRegistry.THROUGH_RING.get().getDefaultInstance();item.getOrCreateTag().putString("custom","preserved");
        var t=TunnelService.place(p,a,item);h.assertTrue(t!=null,"Placement failed");
        var data=TunnelData.load(TunnelData.get(h.getLevel()).save(new CompoundTag()));var restored=data.find(t.id());
        h.assertTrue(restored!=null&&restored.owner().equals(p.getUUID())&&restored.a().equals(t.a())&&restored.b().equals(t.b())&&restored.item().getTag().getString("custom").equals("preserved"),"Ledger NBT lost data");
        var copy=new RingEndpoint(GadgetRegistry.RING_ENDPOINT.get(),h.getLevel());copy.load(endpoint(h,t,true).saveWithoutId(new CompoundTag()));
        h.assertTrue(copy.tunnelId().equals(t.id())&&copy.second()&&copy.end().equals(t.b()),"Endpoint NBT lost orientation/link");
        TunnelService.dismantle(h.getLevel(),t.id(),t.b(),p);h.assertTrue(drops(h).get(0).getItem().getTag().getString("custom").equals("preserved"),"Refund lost custom NBT");h.succeed();
    }
    @GameTest(template="ring_arena") public static void takeCopterVelocityAndMovementHook(GameTestHelper h) {
        var p=new TestPlayer(h);var a=floor(h,2);var t=place(h,p,a);touch(p,t.b());
        p.setItemSlot(EquipmentSlot.HEAD,GadgetRegistry.TAKE_COPTER.get().getDefaultInstance());p.setOnGround(false);
        FlightController.input(p,true,0,1);FlightController.tick(new TickEvent.PlayerTickEvent(TickEvent.Phase.END,p));
        h.assertTrue(FlightController.isThrusting(p),"Flight not active");
        p.setDeltaMovement(.12,.24,.18);
        h.assertTrue(TunnelService.travel(p,endpoint(h,t,true).getId(),new Vec3(0,.24,0)),"Powered ceiling crossing failed");
        h.assertTrue(p.getDeltaMovement().distanceTo(new Vec3(.12,.24,.18))<1e-8,"Flight velocity modified in travel");
        FlightController.tick(new TickEvent.PlayerTickEvent(TickEvent.Phase.END,p));
        h.assertTrue(Math.abs(p.getDeltaMovement().y-.28)<1e-6,"Teleport displacement polluted lift integrator");
        p.setDeltaMovement(Vec3.ZERO);Vec3 before=p.position();p.move(MoverType.SELF,new Vec3(.15,0,0));
        h.assertTrue(Math.abs(TunnelMovement.velocity(p).x-(p.getX()-before.x))<1e-8,"Mixin movement observation did not run");
        TunnelService.dismantle(h.getLevel(),t.id(),t.a(),p);h.succeed();
    }
    @GameTest(template="ring_arena") public static void bothBuriedEndsRecoverExactlyOnce(GameTestHelper h) {
        var p=new TestPlayer(h);var a=wall(h,1);var t=place(h,p,a);
        h.getLevel().setBlockAndUpdate(pos(h,4,3,6),Blocks.STONE.defaultBlockState());
        h.getLevel().setBlockAndUpdate(pos(h,6,3,6),Blocks.STONE.defaultBlockState());
        TunnelService.reconcile(h.getLevel(),t);TunnelService.reconcile(h.getLevel(),t);
        h.assertTrue(TunnelData.get(h.getLevel()).find(t.id())==null&&drops(h).size()==1,"Both covered surfaces stranded or duplicated the ring");
        h.assertTrue(h.getLevel().getBlockState(pos(h,4,3,6)).is(Blocks.STONE)&&h.getLevel().getBlockState(pos(h,6,3,6)).is(Blocks.STONE),"Recovery erased covering blocks");h.succeed();
    }
    @GameTest(template="ring_arena") public static void itemPlacementConsumesOneAndFailureConsumesNone(GameTestHelper h) {
        var p=new TestPlayer(h);wall(h,1);touch(p,new TunnelEnd(Vec3.atLowerCornerOf(pos(h,5,3,6)).add(0,.9,.5),Direction.WEST));
        p.getAbilities().instabuild=true;p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,GadgetRegistry.THROUGH_RING.get().getDefaultInstance());
        var hit=new BlockHitResult(Vec3.atLowerCornerOf(pos(h,5,4,6)).add(0,.2,.5),Direction.WEST,pos(h,5,4,6),false);
        var context=new net.minecraft.world.item.context.UseOnContext(p,net.minecraft.world.InteractionHand.MAIN_HAND,hit);
        h.assertTrue(GadgetRegistry.THROUGH_RING.get().useOn(context).consumesAction()&&p.getMainHandItem().isEmpty(),"Creative placement failed to consume its one refundable item");
        var t=TunnelData.get(h.getLevel()).all().stream().filter(v->v.owner().equals(p.getUUID())).findFirst().orElseThrow();
        TunnelService.dismantle(h.getLevel(),t.id(),t.a(),p);
        h.getLevel().setBlockAndUpdate(pos(h,5,4,6),Blocks.BEDROCK.defaultBlockState());
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,GadgetRegistry.THROUGH_RING.get().getDefaultInstance());
        GadgetRegistry.THROUGH_RING.get().useOn(context);
        h.assertTrue(p.getMainHandItem().getCount()==1,"Failed bedrock placement consumed an item");h.succeed();
    }
    @GameTest(template="ring_arena",timeoutTicks=200) public static void persistentTunnelAcrossServerRestarts(GameTestHelper h) {
        var l=h.getLevel();UUID owner=UUID.fromString("fd703bed-e7a4-446c-9b85-801782778c95");
        var existing=TunnelData.get(l).all().stream().filter(t->t.owner().equals(owner)).findFirst().orElse(null);
        var a=new TunnelEnd(new Vec3(4096,101.9,4096.5),Direction.WEST);
        var ticketPos=BlockPos.containing(a.center());var chunk=new net.minecraft.world.level.ChunkPos(ticketPos);
        l.getChunkSource().addRegionTicket(net.minecraft.server.level.TicketType.PORTAL,chunk,3,ticketPos);
        for(int x=4094;x<=4100;x++)for(int z=4094;z<=4098;z++)l.getChunk(x>>4,z>>4);
        if(existing==null) {
            for(BlockPos b:BlockPos.betweenClosed(new BlockPos(4093,100,4093),new BlockPos(4100,105,4100)))l.setBlockAndUpdate(b,Blocks.AIR.defaultBlockState());
            for(BlockPos b:BlockPos.betweenClosed(new BlockPos(4096,100,4094),new BlockPos(4097,104,4098)))l.setBlockAndUpdate(b,Blocks.STONE.defaultBlockState());
            var p=new TestPlayer(h);p.setUUID(owner);existing=place(h,p,a);
            existing.item().getOrCreateTag().putString("RestartProof","retained");TunnelData.get(l).setDirty();
        }
        var t=existing;
        h.assertTrue(t.a().equals(a)&&t.length()==2&&t.item().getTag().getString("RestartProof").equals("retained"),"Persisted tunnel changed across process restart");
        if(t.item().getTag().contains("ConfiguredRestartProof"))h.assertTrue(RingSettings.depth(t.item())==30,"Configured depth lost across server process restart");
        else {RingSettings.setDepth(t.item(),30);t.item().getOrCreateTag().putBoolean("ConfiguredRestartProof",true);TunnelData.get(l).setDirty();}
        h.startSequence().thenWaitUntil(()->h.assertTrue(endpoint(h,t,false)!=null&&endpoint(h,t,true)!=null,"Waiting for persistent entity chunks"))
          .thenExecute(()->{
            var one=endpoint(h,t,false);var two=endpoint(h,t,true);
            l.getChunkSource().removeRegionTicket(net.minecraft.server.level.TicketType.PORTAL,chunk,3,ticketPos);
            h.assertTrue(one!=null&&two!=null&&one.tunnelId().equals(t.id())&&two.tunnelId().equals(t.id()),"Both persisted endpoints did not reload: a="+one+" b="+two+" active="+(TunnelData.get(l).find(t.id())!=null)+" ticking="+l.isPositionEntityTicking(ticketPos)+" clear="+TunnelSafety.modelClear(l,t.a())+","+TunnelSafety.modelClear(l,t.b())+" nearby="+l.getEntitiesOfClass(RingEndpoint.class,new AABB(ticketPos).inflate(5)).stream().map(e->e.getUUID()+":"+e.tunnelId()+":"+e.position()).toList());
            h.assertTrue(TunnelSafety.path(l,t.a(),t.length())==null,"Reloaded tunnel path invalid");l.getDataStorage().save();
        }).thenSucceed();
    }
    @GameTest(template="ring_arena") public static void configuredDepthUsesNearestAndRejectsThickerWall(GameTestHelper h) {
        var l=h.getLevel();var a=wall(h,6);
        h.assertTrue("distance".equals(TunnelSafety.search(l,a,1).error())&&"distance".equals(TunnelSafety.search(l,a,5).error()),"1/5 settings accepted six-block wall");
        h.assertTrue(TunnelSafety.search(l,a,6).length()==6,"Exact configured boundary rejected");
        for(BlockPos p:BlockPos.betweenClosed(pos(h,8,1,3),pos(h,10,8,9)))l.removeBlock(p,false);
        h.assertTrue(TunnelSafety.search(l,a,5).length()==3&&TunnelSafety.search(l,a,0).length()==3,"Did not select nearest exit");
        for(BlockPos p:BlockPos.betweenClosed(pos(h,6,1,3),pos(h,7,8,9)))l.removeBlock(p,false);
        h.assertTrue(TunnelSafety.search(l,a,1).length()==1,"One-block depth cannot penetrate one block");h.succeed();
    }
    @GameTest(template="ring_long",timeoutTicks=300) public static void hundredBlockLimitAndBedrockInAutoMode(GameTestHelper h) {
        var l=h.getLevel();var a=wall(h,100);
        h.assertTrue(TunnelSafety.search(l,a,100).length()==100&&TunnelSafety.search(l,a,0).length()==100,"100/auto failed within 100 blocks");
        h.assertTrue("distance".equals(TunnelSafety.search(l,a,99).error()),"99 setting passed a 100-block wall");
        for(BlockPos p:BlockPos.betweenClosed(pos(h,105,1,3),pos(h,105,8,9)))l.setBlockAndUpdate(p,Blocks.STONE.defaultBlockState());
        h.assertTrue("distance".equals(TunnelSafety.search(l,a,100).error())&&"distance".equals(TunnelSafety.search(l,a,0).error()),"100/auto exceeded hard bound");
        l.setBlockAndUpdate(pos(h,52,4,6),Blocks.BEDROCK.defaultBlockState());
        h.assertTrue("bedrock".equals(TunnelSafety.search(l,a,100).error())&&"bedrock".equals(TunnelSafety.search(l,a,0).error()),"Deep bedrock bypassed by 100/auto");h.succeed();
    }
    @GameTest(template="ring_long",timeoutTicks=200) public static void autoTwentyThreeAndConfiguredRefundBothSides(GameTestHelper h) {
        var p=new TestPlayer(h);var a=wall(h,23);
        h.assertTrue(TunnelSafety.search(h.getLevel(),a,0).length()==23,"Auto failed on 23-block wall");
        h.assertTrue(TunnelSafety.search(h.getLevel(),a,50).length()==23,"50 treated as exact displacement");
        for(boolean side:new boolean[]{false,true}) {
            var item=GadgetRegistry.THROUGH_RING.get().getDefaultInstance();RingSettings.setDepth(item,30);
            var t=TunnelService.place(p,a,item);h.assertTrue(t!=null&&t.length()==23&&RingSettings.depth(t.item())==30,"Placement lost depth");
            var saved=TunnelData.load(TunnelData.get(h.getLevel()).save(new CompoundTag()));
            h.assertTrue(RingSettings.depth(saved.find(t.id()).item())==30,"World save lost depth");
            touch(p,t.end(side));endpoint(h,t,side).hurt(h.getLevel().damageSources().playerAttack(p),1);
            // Long-corridor destination lies just beyond the small helper's drop bounds.
            var items=h.getLevel().getEntitiesOfClass(ItemEntity.class,new AABB(pos(h,0,0,0),pos(h,112,12,14))).stream().filter(e->e.getItem().is(GadgetRegistry.THROUGH_RING.get())).toList();
            h.assertTrue(items.size()==1&&items.get(0).getItem().getCount()==1&&RingSettings.depth(items.get(0).getItem())==30&&t.end(side).distance(items.get(0).position())>0,"Refund count/side/settings wrong");items.forEach(ItemEntity::discard);
        }
        h.succeed();
    }
    @GameTest(template="ring_arena") public static void heldItemConfigValidatesIdentityReplayAndRange(GameTestHelper h) {
        var p=new TestPlayer(h);var main=net.minecraft.world.InteractionHand.MAIN_HAND;var off=net.minecraft.world.InteractionHand.OFF_HAND;
        var a=GadgetRegistry.THROUGH_RING.get().getDefaultInstance();var b=GadgetRegistry.THROUGH_RING.get().getDefaultInstance();p.setItemInHand(main,a);p.setItemInHand(off,b);p.setShiftKeyDown(true);
        GadgetRegistry.THROUGH_RING.get().use(h.getLevel(),p,main);
        h.assertTrue(p.settings!=null&&p.settings.open()&&p.settings.depth()==TunnelTuning.DEFAULT_PENETRATION_DEPTH,"Shift right click did not open default settings");
        var token=p.settings.session();RingConfigService.handle(p,new RingNetwork.Configure(token,Integer.MAX_VALUE,true));
        h.assertTrue(RingSettings.depth(a)==100&&RingSettings.depth(b)==16,"Server did not clamp/update only the held stack");
        RingConfigService.handle(p,new RingNetwork.Configure(token,1,true));h.assertTrue(RingSettings.depth(a)==100,"Replayed token changed stack");
        RingConfigService.open(p,main);RingConfigService.handle(p,new RingNetwork.Configure(p.settings.session(),Integer.MIN_VALUE,true));h.assertTrue(RingSettings.depth(a)==0,"Negative setting not clamped to auto");
        RingConfigService.open(p,main);token=p.settings.session();p.setItemInHand(main,b);RingConfigService.handle(p,new RingNetwork.Configure(token,47,true));
        h.assertTrue(RingSettings.depth(a)==0&&RingSettings.depth(b)==16,"Swapped stack was configured by stale GUI");
        p.setItemInHand(main,a);RingConfigService.open(p,off);token=p.settings.session();RingConfigService.handle(p,new RingNetwork.Configure(UUID.randomUUID(),99,true));
        RingConfigService.handle(p,new RingNetwork.Configure(token,23,true));h.assertTrue(RingSettings.depth(b)==23&&RingSettings.depth(a)==0,"Offhand save/forged token isolation failed");
        RingConfigService.open(p,main);RingConfigService.handle(p,new RingNetwork.Configure(p.settings.session(),99,false));h.assertTrue(RingSettings.depth(a)==0,"Cancel mutated stack");
        RingConfigService.open(p,main);token=p.settings.session();p.tickCount+=TunnelTuning.CONFIG_SESSION_TICKS+1;RingConfigService.handle(p,new RingNetwork.Configure(token,99,true));h.assertTrue(RingSettings.depth(a)==0,"Expired GUI mutated stack");h.succeed();
    }
    @GameTest(template="ring_arena") public static void smallContactNeedsDirectionNotFullPlayerFit(GameTestHelper h) {
        var a=wall(h,1);var p=new TestPlayer(h);touch(p,a);
        h.assertTrue(a.bounds().getYsize()==1&&a.bounds().getZsize()==1,"Legacy large endpoint bounds remain");
        var partial=p.getBoundingBox().move(0,.65,.5);
        h.assertTrue(TunnelMovement.contactFraction(a,partial,new Vec3(.2,0,0))!=null,"Partial body contact incorrectly requires fitting through circle");
        h.assertTrue(TunnelMovement.contactFraction(a,partial,Vec3.ZERO)==null&&TunnelMovement.contactFraction(a,partial,new Vec3(0,0,.2))==null&&TunnelMovement.contactFraction(a,partial,new Vec3(-.2,0,0))==null,"Idle/lateral/outward motion triggered");
        h.assertTrue(TunnelMovement.contactFraction(a,partial.move(0,0,1),new Vec3(.2,0,0))==null,"Nearby non-contact triggered");h.succeed();
    }
    @GameTest(template="ring_arena",timeoutTicks=100) public static void cooldownAndExitContactMustClearBeforeReturn(GameTestHelper h) {
        var p=new TestPlayer(h);var a=wall(h,1);var t=place(h,p,a);touch(p,a);
        h.assertTrue(TunnelService.travel(p,endpoint(h,t,false).getId(),new Vec3(.4,0,0)),"Initial travel failed");
        h.assertTrue(!p.getBoundingBox().intersects(t.b().triggerBounds()),"Exit spawned inside trigger region");
        touch(p,t.b());h.assertTrue(!TunnelService.travel(p,endpoint(h,t,true).getId(),new Vec3(-.4,0,0)),"Immediate return bypassed cooldown");
        h.runAfterDelay(TunnelTuning.TRAVEL_COOLDOWN+1,()->{
            h.assertTrue(!TunnelService.travel(p,endpoint(h,t,true).getId(),new Vec3(-.4,0,0)),"Sustained contact bypassed exit lock");
            p.setPos(p.position().add(t.b().n().scale(.4)));TunnelService.playerTick(new TickEvent.PlayerTickEvent(TickEvent.Phase.END,p));touch(p,t.b());
            h.assertTrue(TunnelService.travel(p,endpoint(h,t,true).getId(),new Vec3(-.4,0,0)),"Normal return blocked after leaving contact region");
            TunnelService.dismantle(h.getLevel(),t.id(),t.a(),p);h.succeed();
        });
    }
    @GameTest(template="ring_arena") public static void unsafeSmallGapIsSkippedAndFloorAutoStillBlocksBedrock(GameTestHelper h) {
        var l=h.getLevel();var a=wall(h,5);
        // One cell of air is enough for the small model, but not for the player's complete exit body.
        l.removeBlock(pos(h,6,3,6),false);
        h.assertTrue(TunnelSafety.search(l,a,10).length()==5,"Unsafe interior pocket selected as exit");
        var floor=floor(h,2);l.setBlockAndUpdate(pos(h,6,5,6),Blocks.BEDROCK.defaultBlockState());
        h.assertTrue("bedrock".equals(TunnelSafety.search(l,floor,100).error())&&"bedrock".equals(TunnelSafety.search(l,floor,0).error()),"Floor auto/100 bypassed bedrock");h.succeed();
    }
    @GameTest(template="ring_arena") public static void poweredHorizontalContactKeepsFlightIntegrator(GameTestHelper h) {
        var p=new TestPlayer(h);var a=wall(h,1);var t=place(h,p,a);touch(p,a);
        p.setItemSlot(EquipmentSlot.HEAD,GadgetRegistry.TAKE_COPTER.get().getDefaultInstance());p.setOnGround(false);p.setYRot(-90);
        FlightController.input(p,true,0,1);FlightController.tick(new TickEvent.PlayerTickEvent(TickEvent.Phase.END,p));
        p.setDeltaMovement(.5612,.24,0);
        h.assertTrue(TunnelService.travel(p,endpoint(h,t,false).getId(),new Vec3(.5612,.24,0)),"Powered horizontal contact failed");
        h.assertTrue(p.getDeltaMovement().distanceTo(new Vec3(.5612,.24,0))<1e-8,"Horizontal flight was stopped or reversed");
        FlightController.tick(new TickEvent.PlayerTickEvent(TickEvent.Phase.END,p));
        h.assertTrue(Math.abs(p.getDeltaMovement().y-.28)<1e-6&&p.getDeltaMovement().x>0,"Next flight tick was corrupted by teleport");
        h.assertTrue(!TunnelService.travel(p,endpoint(h,t,true).getId(),new Vec3(-.5612,0,0)),"Powered arrival immediately bounced back");
        TunnelService.dismantle(h.getLevel(),t.id(),t.b(),p);
        var q=new TestPlayer(h);var again=place(h,q,a);touch(q,a);q.setDeltaMovement(-.2,.12,0);
        h.assertTrue(TunnelService.travel(q,endpoint(h,again,false).getId(),new Vec3(.4,0,0))&&q.getDeltaMovement().x>=0&&q.getDeltaMovement().y==.12,"Stale reversed velocity pushed player into exit wall");
        TunnelService.dismantle(h.getLevel(),again.id(),again.b(),q);h.succeed();
    }
    @GameTest(template="ring_arena") public static void legacyNbtUsesSmallBoundsAndDefaultDepth(GameTestHelper h) {
        var p=new TestPlayer(h);var a=wall(h,1);var t=place(h,p,a);
        var saved=TunnelData.get(h.getLevel()).save(new CompoundTag());
        for(var raw:saved.getList("Active",net.minecraft.nbt.Tag.TAG_COMPOUND)) {
            var n=(CompoundTag)raw;
            if(n.getUUID("Id").equals(t.id()))n.getCompound("Item").getCompound("tag").remove(RingSettings.DEPTH_KEY);
        }
        var old=TunnelData.load(saved).find(t.id());
        h.assertTrue(old!=null&&old.a().equals(t.a())&&old.b().equals(t.b())&&RingSettings.depth(old.item())==TunnelTuning.DEFAULT_PENETRATION_DEPTH,"Legacy item/endpoints no longer load with default depth");
        h.assertTrue(old.a().bounds().getYsize()==1,"Legacy endpoint retained large geometry");
        for(var raw:saved.getList("Active",net.minecraft.nbt.Tag.TAG_COMPOUND)) {var n=(CompoundTag)raw;if(n.getUUID("Id").equals(t.id()))n.putInt("Length",Integer.MAX_VALUE);}
        h.assertTrue(TunnelData.load(saved).find(t.id())==null,"Corrupt legacy length could trigger unbounded scan");
        TunnelService.dismantle(h.getLevel(),t.id(),t.a(),p);h.succeed();
    }
}
