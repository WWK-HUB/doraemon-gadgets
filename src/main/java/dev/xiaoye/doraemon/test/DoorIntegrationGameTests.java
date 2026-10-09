package dev.xiaoye.doraemon.test;

import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.anywheredoor.*;
import dev.xiaoye.doraemon.network.DoorNetwork;
import dev.xiaoye.doraemon.registry.GadgetRegistry;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.*;
import net.minecraft.network.protocol.game.ClientboundCustomPayloadPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.*;
import net.minecraftforge.gametest.*;
import java.util.*;

@GameTestHolder(DoraemonGadgets.MOD_ID)
@PrefixGameTestTemplate(false)
public final class DoorIntegrationGameTests {
    private static BlockPos pos(GameTestHelper h,int x,int z) {return h.absolutePos(new BlockPos(x,2,z));}
    private static AnywhereDoorBlockEntity place(GameTestHelper h,BlockPos p) {return AnywhereDoorGameTests.place(h,p);}
    private static int items(GameTestHelper h) {
        return h.getLevel().getEntitiesOfClass(ItemEntity.class,new AABB(h.absolutePos(BlockPos.ZERO),h.absolutePos(new BlockPos(16,8,16))))
                .stream().filter(e->e.getItem().is(GadgetRegistry.ANYWHERE_DOOR.get())).mapToInt(e->e.getItem().getCount()).sum();
    }
    private static void clearItems(GameTestHelper h) {
        h.getLevel().getEntitiesOfClass(ItemEntity.class,new AABB(h.absolutePos(BlockPos.ZERO),h.absolutePos(new BlockPos(16,8,16)))).forEach(ItemEntity::discard);
    }
    @GameTest(template="door_arena") public static void pairRoundTripAndOneRefund(GameTestHelper h) {
        var l=h.getLevel();var a=place(h,pos(h,3,3));var b=place(h,pos(h,11,11));DoorPairService.connect(a,b);
        var id=a.pairId;var savedA=a.saveWithFullMetadata();var savedB=b.saveWithFullMetadata();
        a.load(savedA);b.load(savedB);
        var ledger=DoorLinkData.load(DoorLinkData.get(l.getServer()).save(new CompoundTag()));
        h.assertTrue(ledger.find(id).other(a).matches(b)&&DoorPairService.matches(a,b),"Pair NBT did not survive reload");
        l.destroyBlock(b.getBlockPos(),true);
        h.assertTrue(items(h)==1,"Breaking a pair must refund exactly one item");
        h.assertTrue(l.isEmptyBlock(a.getBlockPos())&&l.isEmptyBlock(a.getBlockPos().above())&&l.isEmptyBlock(b.getBlockPos().above()),"Paired halves remain");
        h.assertTrue(DoorLinkData.get(l.getServer()).isRetired(id),"Retired link is not persisted");
        // A delayed stale BE copy loaded after cleanup must disappear with no additional refund.
        var stale=place(h,a.getBlockPos());stale.load(savedA);DoorPairService.validate(l,stale.getBlockPos(),stale);
        h.assertTrue(l.isEmptyBlock(a.getBlockPos())&&items(h)==1,"Stale pair resurrected/duplicated an item");h.succeed();
    }
    @GameTest(template="door_arena") public static void explosionOfBothEndsNeverDuplicates(GameTestHelper h) {
        for(int i=0;i<8;i++) {
            clearItems(h);var a=place(h,pos(h,3,3));var b=place(h,pos(h,11,11));DoorPairService.connect(a,b);
            var explosion=new Explosion(h.getLevel(),null,0,0,0,1,false,Explosion.BlockInteraction.DESTROY);
            explosion.getToBlow().addAll(List.of(a.getBlockPos(),a.getBlockPos().above(),b.getBlockPos(),b.getBlockPos().above()));
            explosion.finalizeExplosion(false);
            h.assertTrue(items(h)==1,"Explosion of both ends produced "+items(h)+" doors");
            h.assertTrue(h.getLevel().isEmptyBlock(a.getBlockPos())&&h.getLevel().isEmptyBlock(b.getBlockPos()),"Explosion left a paired end");
        }
        h.succeed();
    }
    @GameTest(template="door_arena") public static void playerLootAfterRemovalAndStaleChunkBeforeTick(GameTestHelper h) {
        var l=h.getLevel();var a=place(h,pos(h,3,3));var b=place(h,pos(h,11,11));DoorPairService.connect(a,b);
        var staleTag=a.saveWithFullMetadata();var state=b.getBlockState();var bp=b.getBlockPos();
        // ServerPlayerGameMode removes the block BEFORE calling playerDestroy with the captured BE.
        l.removeBlock(bp,false);
        GadgetRegistry.ANYWHERE_DOOR_BLOCK.get().playerDestroy(l,h.makeMockSurvivalPlayer(),bp,state,b,net.minecraft.world.item.ItemStack.EMPTY);
        h.assertTrue(items(h)==1,"Player loot after onRemove lost/duplicated refund");
        var stale=place(h,a.getBlockPos());stale.load(staleTag);
        // A player can break a freshly loaded stale chunk before its first BE tick.
        l.destroyBlock(stale.getBlockPos(),true);
        h.assertTrue(items(h)==1,"Stale chunk refunded before reconciliation tick");h.succeed();
    }
    @GameTest(template="door_arena") public static void commandsAndBrokenPairsAreSafe(GameTestHelper h) {
        var l=h.getLevel();var a=place(h,pos(h,3,3));var b=place(h,pos(h,11,11));DoorPairService.connect(a,b);
        l.setBlockAndUpdate(a.getBlockPos().above(),Blocks.STONE.defaultBlockState());
        h.assertTrue(l.isEmptyBlock(a.getBlockPos())&&l.isEmptyBlock(b.getBlockPos())&&items(h)==0,"Command remove upper duplicated or left a peer");
        h.assertTrue(l.getBlockState(a.getBlockPos().above()).is(Blocks.STONE),"Cleanup erased replacement block");
        l.removeBlock(a.getBlockPos().above(),false);
        a=place(h,pos(h,3,3));b=place(h,pos(h,11,11));DoorPairService.connect(a,b);
        UUID old=a.pairId;b.pairId=UUID.randomUUID();
        h.assertTrue(!DoorPairService.matches(a,b),"Mismatched pair accepted");DoorPairService.broken(a);
        h.assertTrue(a.pairId==null&&l.getBlockEntity(b.getBlockPos())==b&&DoorLinkData.get(l.getServer()).isRetired(old),"Mismatch deleted unrelated identity");
        h.succeed();
    }
    @GameTest(template="door_arena") public static void safetyRejectsObstructionsHazardsAndEntities(GameTestHelper h) {
        var l=h.getLevel();BlockPos p=pos(h,8,8);
        Waypoint w=new Waypoint(UUID.randomUUID(),UUID.randomUUID(),"安全","",l.dimension().location(),p,1,Direction.EAST);
        h.assertTrue(DoorSafety.find(l,w,null)!=null,"Empty supported arena rejected");
        l.setBlockAndUpdate(p,Blocks.BEDROCK.defaultBlockState());
        var nearby=DoorSafety.find(l,w,null);
        h.assertTrue(nearby!=null&&!nearby.door().equals(p)&&l.getBlockState(p).is(Blocks.BEDROCK),"Occupied target overwritten");
        l.removeBlock(p,false);
        var stand=new net.minecraft.world.entity.decoration.ArmorStand(l,p.getX()+.5,p.getY(),p.getZ()+.5);l.addFreshEntity(stand);
        h.assertTrue(!DoorSafety.doorSpace(l,p),"Door would cover an entity");stand.discard();
        for(BlockPos floor:BlockPos.betweenClosed(p.offset(-5,-1,-5),p.offset(5,-1,5))) l.setBlockAndUpdate(floor,Blocks.MAGMA_BLOCK.defaultBlockState());
        h.assertTrue(!DoorSafety.supported(l,p),"Magma floor accepted directly");
        for(BlockPos cell:BlockPos.betweenClosed(p.offset(-5,-3,-5),p.offset(5,3,5))) l.setBlock(cell,Blocks.LAVA.defaultBlockState(),2);
        h.assertTrue(DoorSafety.find(l,w,null)==null,"Hazardous floor accepted");
        for(BlockPos cell:BlockPos.betweenClosed(p.offset(-5,-3,-5),p.offset(5,3,5))) l.setBlock(cell,Blocks.AIR.defaultBlockState(),2);
        h.assertTrue(DoorSafety.find(l,w,null)==null,"Unsupported high-altitude target accepted");h.succeed();
    }
    @GameTest(template="door_arena") public static void orphanStructureAndPistons(GameTestHelper h) {
        var l=h.getLevel();var p=pos(h,8,8);var d=place(h,p);
        h.assertTrue(d.getBlockState().getPistonPushReaction()==net.minecraft.world.level.material.PushReaction.BLOCK,"Door can be pushed");
        l.removeBlock(p.below(),false);
        h.runAfterDelay(3,()->{
            h.assertTrue(l.isEmptyBlock(p)&&l.isEmptyBlock(p.above())&&items(h)==1,"Support loss does not recover one complete door");
            l.setBlockAndUpdate(p,Blocks.DIAMOND_BLOCK.defaultBlockState());
            var s=GadgetRegistry.ANYWHERE_DOOR_BLOCK.get().defaultBlockState().setValue(AnywhereDoorBlock.HALF,DoubleBlockHalf.UPPER);
            l.setBlockAndUpdate(p.above(),s);GadgetRegistry.ANYWHERE_DOOR_BLOCK.get().tick(s,l,p.above(),l.random);
            h.assertTrue(l.getBlockState(p).is(Blocks.DIAMOND_BLOCK)&&l.isEmptyBlock(p.above()),"Orphan cleanup destroyed unrelated support");h.succeed();
        });
    }
    private static final class TestPlayer extends ServerPlayer {
        CompoundTag snapshot;
        String lastMessage="";
        @Override public void displayClientMessage(net.minecraft.network.chat.Component text,boolean actionBar) {lastMessage=text.getString();}
        TestPlayer(GameTestHelper h) {
            super(h.getLevel().getServer(),h.getLevel(),new com.mojang.authlib.GameProfile(UUID.randomUUID(),"door-tester"));
            connection=new ServerGamePacketListenerImpl(server,new Connection(PacketFlow.SERVERBOUND) {
                @Override public void send(Packet<?> packet) {
                    if(packet instanceof ClientboundCustomPayloadPacket payload&&payload.getIdentifier().getPath().equals("main")) {
                        var buf=new net.minecraft.network.FriendlyByteBuf(payload.getData().duplicate());
                        if(buf.readVarInt()==3) snapshot=buf.readNbt();
                    }
                }
            },this);
        }
    }
    @GameTest(template="door_arena") public static void savedWorldDataAcrossServerRuns(GameTestHelper h) {
        var l=h.getLevel();var data=WaypointData.get(l.getServer());
        UUID owner=UUID.fromString("d74e4368-8704-443a-98b5-ec1d5e7b1e60");
        var existing=data.list(owner);
        if(Boolean.getBoolean("doraemon.compat.expectExisting")) h.assertTrue(!existing.isEmpty(),"Existing world waypoint was lost on restart");
        if(existing.isEmpty()) data.create(owner,"重启验证","备注保持",l.dimension().location(),new BlockPos(2048,100,2048),Direction.WEST);
        else h.assertTrue(existing.size()==1&&existing.get(0).name().equals("重启验证")&&existing.get(0).note().equals("备注保持")
                &&existing.get(0).facing()==Direction.WEST&&existing.get(0).createdAt()>0,"SavedData failed across JVM restarts");
        BlockPos pa=new BlockPos(2048,100,2048),pb=pa.offset(8,0,8);
        l.getChunk(pa.getX()>>4,pa.getZ()>>4);l.getChunk(pb.getX()>>4,pb.getZ()>>4);
        var a=AnywhereDoorBlock.at(l,pa);var b=AnywhereDoorBlock.at(l,pb);
        if(Boolean.getBoolean("doraemon.compat.expectExisting")) h.assertTrue(a!=null&&b!=null,"Existing world door pair was lost on restart");
        if(a==null&&b==null) {a=place(h,pa);b=place(h,pb);a.owner=owner;a.binding=data.list(owner).get(0).id();DoorPairService.connect(a,b);}
        h.assertTrue(a!=null&&b!=null&&DoorPairService.matches(a,b)&&a.binding.equals(data.list(owner).get(0).id()),"Persistent world pair/binding lost across restart");
        // Leave this isolated fixture in the GameTest world so the next server process reads it from disk.
        l.getDataStorage().save();h.succeed();
    }
    @GameTest(template="door_arena",timeoutTicks=900) public static void unloadedDestinationAndRemoteCleanup(GameTestHelper h) {
        var l=h.getLevel();var p=new TestPlayer(h);var a=place(h,pos(h,8,8));a.owner=p.getUUID();
        p.setPos(a.getBlockPos().getX()+1.5,a.getBlockPos().getY(),a.getBlockPos().getZ()+.5);
        BlockPos remote=new BlockPos(8192,100,8192);
        l.getChunk(remote.getX()>>4,remote.getZ()>>4);
        for(BlockPos cell:BlockPos.betweenClosed(remote.offset(-2,-1,-2),remote.offset(2,-1,2))) l.setBlockAndUpdate(cell,Blocks.STONE.defaultBlockState());
        for(BlockPos cell:BlockPos.betweenClosed(remote.offset(-2,0,-2),remote.offset(2,2,2))) l.setBlockAndUpdate(cell,Blocks.AIR.defaultBlockState());
        var w=WaypointData.get(p.server).create(p.getUUID(),"未加载区块","",l.dimension().location(),remote,Direction.NORTH);a.binding=w.id();
        h.startSequence().thenWaitUntil(()->h.assertTrue(!l.hasChunkAt(remote),"Waiting for remote fixture to unload"))
            .thenExecute(()->DoorTravelService.use(p,a))
            .thenWaitUntil(()->h.assertTrue(a.pairId!=null,"Waiting for unloaded target trip: "+p.lastMessage))
            .thenExecute(()->{
                h.assertTrue(p.position().distanceTo(Vec3.atBottomCenterOf(remote))<2,"Unloaded destination was not reached");
                var b=AnywhereDoorBlock.at(l,a.peerPos);h.assertTrue(DoorPairService.matches(a,b),"Unloaded target pair invalid");
            })
            .thenWaitUntil(()->h.assertTrue(!l.hasChunkAt(remote),"Waiting for peer chunk to unload before cleanup"))
            .thenExecute(()->{BlockPos peer=a.peerPos;l.destroyBlock(a.getBlockPos(),true);h.assertTrue(l.isEmptyBlock(peer),"Unloaded peer cleanup failed");})
            .thenSucceed();
    }
    @GameTest(template="door_arena",timeoutTicks=100) public static void interruptedTripsDoNotGenerateDoors(GameTestHelper h) {
        var l=h.getLevel();var p=new TestPlayer(h);var a=place(h,pos(h,3,3));a.owner=p.getUUID();
        p.setPos(a.getBlockPos().getX()+1.5,a.getBlockPos().getY(),a.getBlockPos().getZ()+.5);
        var w=WaypointData.get(p.server).create(p.getUUID(),"取消测试","",l.dimension().location(),pos(h,11,11),Direction.SOUTH);a.binding=w.id();
        DoorTravelService.use(p,a);l.destroyBlock(a.getBlockPos(),true);
        h.runAfterDelay(5,()->{
            h.assertTrue(AnywhereDoorBlock.at(l,w.pos())==null&&items(h)==1,"Broken source still generated destination");
            var door=place(h,pos(h,3,3));door.owner=p.getUUID();door.binding=w.id();
            DoorTravelService.use(p,door);p.setHealth(0);
            h.runAfterDelay(5,()->{h.assertTrue(door.pairId==null&&AnywhereDoorBlock.at(l,w.pos())==null,"Dead player generated destination");h.succeed();});
        });
    }
    @GameTest(template="door_arena") public static void configurationAuthorizationAndReplay(GameTestHelper h) {
        var p=new TestPlayer(h);var a=place(h,pos(h,5,5));a.owner=p.getUUID();p.setPos(a.getBlockPos().getX()+1.5,a.getBlockPos().getY(),a.getBlockPos().getZ()+.5);
        DoorConfigService.open(p,a);h.assertTrue(p.snapshot!=null,"No authorized snapshot");var token=p.snapshot.getUUID("Session");
        var request=new DoorNetwork.Request(token,DoorNetwork.Action.CREATE,null,"家","备注");
        DoorConfigService.handle(p,request);token=p.snapshot.getUUID("Session");DoorConfigService.handle(p,request);
        h.assertTrue(p.snapshot.getBoolean("Rejected") && p.snapshot.getUUID("ReplyTo").equals(request.session()), "A replay must receive an explicit rejection");
        var data=WaypointData.get(p.server);h.assertTrue(data.list(p.getUUID()).size()==1,"Replayed create request duplicated a waypoint");
        var other=new TestPlayer(h);other.setPos(p.getX(),p.getY(),p.getZ());DoorConfigService.open(other,a);
        h.assertTrue(other.snapshot==null&&data.list(other.getUUID()).isEmpty(),"Other player received private data");
        var foreign=data.create(p.getUUID(),"下界","",ResourceLocation.tryParse("minecraft:the_nether"),a.getBlockPos(),Direction.NORTH);
        DoorConfigService.handle(p,new DoorNetwork.Request(token,DoorNetwork.Action.BIND,foreign.id(),"",""));
        h.assertTrue(foreign.id().equals(a.binding),"Registered cross-dimension bind rejected");
        token=p.snapshot.getUUID("Session");p.setPos(p.getX()+100,p.getY(),p.getZ());
        DoorConfigService.handle(p,new DoorNetwork.Request(token,DoorNetwork.Action.CREATE,null,"远程伪造",""));
        h.assertTrue(data.list(p.getUUID()).size()==2,"Out-of-reach client mutated database");h.succeed();
    }
    @GameTest(template="door_arena",timeoutTicks=300) public static void travelCreatesOnePairAndReturns(GameTestHelper h) {
        var l=h.getLevel();var p=new TestPlayer(h);var a=place(h,pos(h,3,3));a.owner=p.getUUID();
        p.setPos(a.getBlockPos().getX()+1.5,a.getBlockPos().getY(),a.getBlockPos().getZ()+.5);
        var w=WaypointData.get(p.server).create(p.getUUID(),"目的地","",l.dimension().location(),pos(h,11,11),Direction.SOUTH);a.binding=w.id();
        h.assertTrue(DoorSafety.exit(l,a.getBlockPos(),Direction.NORTH,p)!=null,"Source exit unsafe before travel: "+
                java.util.Arrays.stream(new Direction[]{Direction.NORTH,Direction.SOUTH,Direction.EAST,Direction.WEST}).map(dir->{
                    BlockPos ep=a.getBlockPos().relative(dir);return dir+" "+l.getBlockState(ep)+" floor="+l.getBlockState(ep.below())+" entities="+l.getEntities(null,new AABB(ep).expandTowards(0,1,0))+" height="+p.getBbHeight();
                }).toList());
        DoorTravelService.use(p,a);
        h.startSequence().thenWaitUntil(()->h.assertTrue(a.pairId!=null,"Waiting for destination generation"))
            .thenExecute(()->{
                var b=AnywhereDoorBlock.at(l,a.peerPos);h.assertTrue(DoorPairService.matches(a,b),"No valid pair after travel");
                h.assertTrue(p.position().distanceTo(Vec3.atBottomCenterOf(b.getBlockPos()))<2,"Player did not arrive by destination door");
                h.assertTrue(l.noCollision(p,p.getBoundingBox()),"Player arrived inside geometry");
                h.assertTrue(DoorSafety.exit(l,a.getBlockPos(),Direction.NORTH,p)!=null,"Source exit unsafe after travel: "+
                        java.util.Arrays.stream(new Direction[]{Direction.NORTH,Direction.SOUTH,Direction.EAST,Direction.WEST}).map(dir->{
                            BlockPos ep=a.getBlockPos().relative(dir);return dir+" "+l.getBlockState(ep)+" floor="+l.getBlockState(ep.below())+" entities="+l.getEntities(null,new AABB(ep).expandTowards(0,1,0));
                        }).toList());
                UUID id=a.pairId;DoorTravelService.use(p,b);
                h.startSequence().thenWaitUntil(()->h.assertTrue(p.position().distanceTo(Vec3.atBottomCenterOf(a.getBlockPos()))<2,"Waiting for return: "+p.lastMessage))
                    .thenExecute(()->{h.assertTrue(id.equals(a.pairId)&&DoorPairService.matches(a,b),"Repeat travel made another pair");l.destroyBlock(b.getBlockPos(),true);h.assertTrue(items(h)==1&&l.isEmptyBlock(a.getBlockPos()),"Final refund duplicated");})
                    .thenSucceed();
            });
    }
}
