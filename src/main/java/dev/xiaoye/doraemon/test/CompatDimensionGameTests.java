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
    private CompatDimensionGameTests() {}
}
