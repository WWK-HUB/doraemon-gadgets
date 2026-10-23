package dev.xiaoye.doraemon.test;

import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.anywheredoor.*;
import dev.xiaoye.doraemon.registry.GadgetRegistry;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityTravelToDimensionEvent;
import net.minecraftforge.gametest.*;
import java.util.function.Consumer;

@GameTestHolder(DoraemonGadgets.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CompatDimensionGameTests {
    @GameTest(template="door_arena",timeoutTicks=400)
    public static void crossDimensionTravelPersistsPairAndHonorsDenial(GameTestHelper h) {
        var p=CompatGameTests.player(h); var source=AnywhereDoorGameTests.place(h,h.absolutePos(new BlockPos(3,2,3)));
        source.owner=p.getUUID(); p.setPos(source.getBlockPos().getX()+1.5,source.getBlockPos().getY(),source.getBlockPos().getZ()+.5);
        var nether=p.server.getLevel(Level.NETHER);
        BlockPos target=new BlockPos(256,80,256);
        for(BlockPos cell:BlockPos.betweenClosed(target.offset(-4,-1,-4),target.offset(4,4,4)))
            nether.setBlockAndUpdate(cell,cell.getY()==79 ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState());
        var state=GadgetRegistry.ANYWHERE_DOOR_BLOCK.get().defaultBlockState().setValue(AnywhereDoorBlock.FACING,Direction.NORTH);
        nether.setBlockAndUpdate(target,state); nether.setBlockAndUpdate(target.above(),state.setValue(AnywhereDoorBlock.HALF,DoubleBlockHalf.UPPER));
        var peer=AnywhereDoorBlock.at(nether,target); peer.placed(p.getUUID(),new net.minecraft.world.item.ItemStack(GadgetRegistry.ANYWHERE_DOOR.get()));
        DoorPairService.connect(source,peer);
        var links=DoorLinkData.load(DoorLinkData.get(p.server).save(new CompoundTag()));
        h.assertTrue(links.find(source.pairId).other(source).dimension().equals(Level.NETHER.location()),"Cross-dimension pair lost on reload");
        var previewEvents=new java.util.concurrent.atomic.AtomicInteger();
        Consumer<EntityTravelToDimensionEvent> preview=e->{if(e.getEntity()==p)previewEvents.incrementAndGet();};
        MinecraftForge.EVENT_BUS.addListener(preview);
        try {
            p.setPos(net.minecraft.world.phys.Vec3.atBottomCenterOf(source.getBlockPos()).add(0,0,-2));
            var query=new dev.xiaoye.doraemon.network.PortalNetwork.Query(java.util.UUID.randomUUID(),false,0,source.getBlockPos(),false);
            for(int i=0;i<20;i++)h.assertTrue(dev.xiaoye.doraemon.portal.PortalLinks.target(p,query)!=null,"Remote preview was unavailable");
            h.assertTrue(previewEvents.get()==0,"Viewing another dimension posted player travel events");
        } finally {MinecraftForge.EVENT_BUS.unregister(preview);}
        var denied=new java.util.concurrent.atomic.AtomicBoolean();
        Consumer<EntityTravelToDimensionEvent> deny=event->{if(event.getEntity()==p){denied.set(true);event.setCanceled(true);}};
        MinecraftForge.EVENT_BUS.addListener(deny); DoorTravelService.use(p,source);
        h.startSequence().thenWaitUntil(()->h.assertTrue(denied.get(),"Waiting for dimension travel permission event"))
            .thenExecute(()->{
            MinecraftForge.EVENT_BUS.unregister(deny);
            h.assertTrue(p.serverLevel()==h.getLevel() && DoorPairService.matches(source,peer),"Travel denial moved player or broke pair");
            DoorTravelService.use(p,source);
            }).thenWaitUntil(()->h.assertTrue(p.serverLevel()==nether,"Waiting for real cross-dimension transfer"))
                .thenExecute(()->{
                    h.assertTrue(p.position().distanceTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(target))<3,"Unsafe remote position");
                    DoorPairService.removed(source); DoorPairService.erase(source);
                    h.assertTrue(AnywhereDoorBlock.at(nether,target)==null,"Cross-dimension peer cleanup failed");
                    p.discard();
                }).thenSucceed();
    }
    @GameTest(template="door_arena") public static void crossDimensionExitChecksTheUprightArrivalBody(GameTestHelper h) {
        var p=CompatGameTests.player(h);var remote=p.server.getLevel(Level.NETHER);
        BlockPos door=new BlockPos(512,80,512);
        for(BlockPos cell:BlockPos.betweenClosed(door.offset(-3,-1,-3),door.offset(3,3,3)))
            remote.setBlockAndUpdate(cell,cell.getY()==79||cell.getY()==82?Blocks.STONE.defaultBlockState():Blocks.AIR.defaultBlockState());
        dev.xiaoye.doraemon.gravitypaint.GravityManager.state(p).lock(
                dev.xiaoye.doraemon.gravitypaint.PaintSurface.of(h.absolutePos(new BlockPos(2,2,2)),Direction.EAST));
        var exit=DoorSafety.exit(remote,door,Direction.NORTH,p);
        h.assertTrue(exit!=null,"Safe upright destination was rejected");
        h.assertTrue(Math.abs(exit.y-door.getY())<1.0E-6,"Destination feet retained the old dimension's gravity frame");
        h.assertTrue(remote.noCollision(p,dev.xiaoye.doraemon.gravitypaint.GravityPlayerGeometry.box(p,exit,Direction.DOWN)),
                "Dimension change would place the upright player inside the ceiling");
        dev.xiaoye.doraemon.gravitypaint.GravityManager.forget(p);p.discard();h.succeed();
    }
    private CompatDimensionGameTests() {}
}
