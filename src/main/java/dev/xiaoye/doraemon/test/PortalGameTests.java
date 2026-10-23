package dev.xiaoye.doraemon.test;

import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.anywheredoor.*;
import dev.xiaoye.doraemon.compat.*;
import dev.xiaoye.doraemon.network.*;
import dev.xiaoye.doraemon.portal.*;
import dev.xiaoye.doraemon.registry.GadgetRegistry;
import dev.xiaoye.doraemon.throughring.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.network.Connection;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.*;
import net.minecraft.network.protocol.game.ClientboundCustomPayloadPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.gametest.*;
import java.util.*;
import java.util.function.Consumer;

@GameTestHolder(DoraemonGadgets.MOD_ID)
@PrefixGameTestTemplate(false)
public final class PortalGameTests {
    private static class Viewer extends ServerPlayer {
        net.minecraft.nbt.CompoundTag snapshot;
        Viewer(GameTestHelper h) {
            super(h.getLevel().getServer(),h.getLevel(),new com.mojang.authlib.GameProfile(UUID.randomUUID(),"portal-test"));
            connection=new ServerGamePacketListenerImpl(server,new Connection(PacketFlow.SERVERBOUND) {
                @Override public void send(Packet<?> packet) {
                    if(packet instanceof ClientboundCustomPayloadPacket payload&&payload.getIdentifier().getPath().equals("main")) {
                        var b=new FriendlyByteBuf(payload.getData().duplicate());if(b.readVarInt()==3)snapshot=b.readNbt();
                    }
                }
            },this);
        }
    }
    private static net.minecraft.core.BlockPos pos(GameTestHelper h,int x,int z) {return h.absolutePos(new BlockPos(x,2,z));}
    @GameTest(template="door_arena",timeoutTicks=150) public static void bindingPreparesBothDoorsWithoutTeleporting(GameTestHelper h) {
        var p=new Viewer(h);var a=AnywhereDoorGameTests.place(h,pos(h,3,3));a.owner=p.getUUID();
        p.setPos(Vec3.atBottomCenterOf(a.getBlockPos()).add(0,0,-2));var before=p.position();
        h.assertTrue(!a.getBlockState().getValue(AnywhereDoorBlock.OPEN),"Unbound door opened");
        var waypoint=WaypointData.get(p.server).create(p.getUUID(),"portal","",p.level().dimension().location(),pos(h,11,11),Direction.SOUTH);
        DoorConfigService.open(p,a);
        DoorConfigService.handle(p,new DoorNetwork.Request(p.snapshot.getUUID("Session"),DoorNetwork.Action.BIND,waypoint.id(),"",""));
        h.startSequence().thenWaitUntil(()->h.assertTrue(a.pairId!=null,"Waiting for binding to build the peer"))
                .thenExecute(()->{
                    var b=AnywhereDoorBlock.at(p.level(),a.peerPos);
                    h.assertTrue(DoorPairService.matches(a,b),"Binding did not make a valid pair");
                    h.assertTrue(a.getBlockState().getValue(AnywhereDoorBlock.OPEN)&&b.getBlockState().getValue(AnywhereDoorBlock.OPEN),"Pair did not open");
                    h.assertTrue(p.position().equals(before),"Configuring a view teleported its viewer");
                    WaypointData.get(p.server).delete(p.getUUID(),waypoint.id());
                    h.assertTrue(DoorPairService.matches(a,b),"Deleting a waypoint destroyed a committed pair");
                    p.level().destroyBlock(a.getBlockPos(),true);
                    h.assertTrue(p.level().isEmptyBlock(b.getBlockPos()),"Removing the source left a remote view endpoint");
                }).thenSucceed();
    }
    @GameTest(template="door_arena",timeoutTicks=150) public static void walkingUsesConnectionRotationAndArrivalLatch(GameTestHelper h) {
        var p=new Viewer(h);var a=AnywhereDoorGameTests.place(h,pos(h,3,3));var b=AnywhereDoorGameTests.place(h,pos(h,11,11));
        a.owner=p.getUUID();b.owner=p.getUUID();DoorPairService.connect(a,b);
        var source=Vec3.atBottomCenterOf(a.getBlockPos());
        p.setPos(source.add(0,0,-.2));p.xo=p.getX();p.yo=p.getY();p.zo=source.z-.6;p.setYRot(0);
        DoorTravelService.walk(p,a);
        h.startSequence().thenWaitUntil(()->h.assertTrue(p.position().distanceToSqr(Vec3.atBottomCenterOf(b.getBlockPos()))<3,"Waiting for walking arrival"))
                .thenExecute(()->{
                    h.assertTrue(Math.abs(net.minecraft.util.Mth.wrapDegrees(p.getYRot()-180))<.01,"Walking direction was not rotated through the pair");
                    h.assertTrue(p.level().noCollision(p,p.getBoundingBox()),"Walking arrival intersected the frame");
                    var destination=Vec3.atBottomCenterOf(b.getBlockPos());
                    p.setPos(destination.add(0,0,-.2));p.zo=destination.z-.6;
                    DoorTravelService.walk(p,b);
                }).thenExecuteAfter(5,()->{
                    h.assertTrue(p.position().distanceToSqr(Vec3.atBottomCenterOf(b.getBlockPos()))<3,"Arrival immediately bounced through the same connection");
                    p.setPos(Vec3.atBottomCenterOf(b.getBlockPos()).add(0,0,-3));
                    DoorTravelService.releaseArrival(new net.minecraftforge.event.TickEvent.PlayerTickEvent(net.minecraftforge.event.TickEvent.Phase.END,p));
                    var destination=Vec3.atBottomCenterOf(b.getBlockPos());
                    p.setPos(destination.add(0,0,-.2));p.xo=p.getX();p.yo=p.getY();p.zo=destination.z-.6;
                    DoorTravelService.walk(p,b);
                }).thenWaitUntil(()->h.assertTrue(p.position().distanceToSqr(Vec3.atBottomCenterOf(a.getBlockPos()))<3,"Walking return stayed permanently latched"))
                .thenSucceed();
    }
    @GameTest(template="door_arena") public static void viewsRejectUnpairedFarawayAndRevokedSources(GameTestHelper h) {
        var p=new Viewer(h);var a=AnywhereDoorGameTests.place(h,pos(h,3,3));var b=AnywhereDoorGameTests.place(h,pos(h,11,11));
        var query=new PortalNetwork.Query(UUID.randomUUID(),false,0,a.getBlockPos(),false);
        p.setPos(Vec3.atBottomCenterOf(a.getBlockPos()).add(0,0,-2));
        h.assertTrue(PortalLinks.resolve(p,query)==null,"Unpaired door exposed a view");
        DoorPairService.connect(a,b);
        h.assertTrue(PortalLinks.resolve(p,query)!=null,"Paired loaded door had no view");
        p.setPos(p.position().add(100,0,0));
        h.assertTrue(PortalLinks.target(p,query)==null,"Remote source coordinates bypassed observer proximity");
        p.setPos(Vec3.atBottomCenterOf(a.getBlockPos()).add(0,0,-2));
        Consumer<CompatAccessEvent> deny=e->{if(e.getPlayer()==p&&e.getAction()==CompatAccessEvent.Action.TELEPORT)e.setCanceled(true);};
        MinecraftForge.EVENT_BUS.addListener(deny);
        try {h.assertTrue(PortalLinks.resolve(p,query)==null&&PortalLinks.target(p,query)==null,"Denied target still exposed world data");}
        finally {MinecraftForge.EVENT_BUS.unregister(deny);}
        p.level().destroyBlock(b.getBlockPos(),true);
        h.assertTrue(PortalLinks.target(p,query)==null,"Retired pair retained a view");h.succeed();
    }
    @GameTest(template="ring_arena") public static void ringViewUsesSavedEndpointsAndRejectsBlockedExit(GameTestHelper h) {
        var level=h.getLevel();var p=new Viewer(h);
        Vec3 center=Vec3.atCenterOf(h.absolutePos(new BlockPos(5,3,5)));
        var end=new TunnelEnd(new Vec3(center.x,center.y,Math.floor(center.z)),Direction.NORTH);
        for(int x=-1;x<=1;x++)for(int y=-1;y<=1;y++)level.setBlockAndUpdate(BlockPos.containing(center).offset(x,y,0),Blocks.STONE.defaultBlockState());
        p.setPos(end.center().add(0,-.9,-2));
        var tunnel=TunnelService.place(p,end,GadgetRegistry.THROUGH_RING.get().getDefaultInstance());
        h.assertTrue(tunnel!=null,"Fixture ring could not be placed");
        var ring=(RingEndpoint)level.getEntity(tunnel.entityId(false));
        var query=new PortalNetwork.Query(UUID.randomUUID(),true,ring.getId(),BlockPos.ZERO,false);
        var link=PortalLinks.resolve(p,query);
        h.assertTrue(link!=null&&link.target().center().equals(tunnel.b().center()),"View invented a different ring exit");
        for(BlockPos pos:BlockPos.betweenClosed(BlockPos.containing(tunnel.b().center()).offset(-2,-2,0),BlockPos.containing(tunnel.b().center()).offset(2,2,2)))
            level.setBlockAndUpdate(pos,Blocks.STONE.defaultBlockState());
        h.assertTrue(PortalLinks.resolve(p,query)==null,"Blocked exit retained a live view");
        TunnelService.dismantle(level,tunnel.id(),end,p);
        h.assertTrue(TunnelData.get(level).find(tunnel.id())==null&&PortalLinks.resolve(p,query)==null,"Dismantled ring retained a connection");h.succeed();
    }
    @GameTest(template="door_arena",timeoutTicks=150) public static void walkingBackFaceCannotBypassExitPermission(GameTestHelper h) {
        var p=new Viewer(h);var a=AnywhereDoorGameTests.place(h,pos(h,3,3));var b=AnywhereDoorGameTests.place(h,pos(h,11,11));
        a.owner=p.getUUID();b.owner=p.getUUID();DoorPairService.connect(a,b);
        var source=Vec3.atBottomCenterOf(a.getBlockPos());
        p.setPos(source.add(0,0,.2));p.xo=p.getX();p.yo=p.getY();p.zo=source.z+.6;
        BlockPos denied=b.getBlockPos().relative(b.getBlockState().getValue(AnywhereDoorBlock.FACING).getOpposite());
        Consumer<CompatAccessEvent> deny=e->{if(e.getPlayer()==p&&e.getAction()==CompatAccessEvent.Action.TELEPORT&&e.getPos().equals(denied))e.setCanceled(true);};
        MinecraftForge.EVENT_BUS.addListener(deny);
        DoorTravelService.walk(p,a);
        h.startSequence().thenWaitUntil(()->h.assertTrue(p.position().distanceToSqr(Vec3.atBottomCenterOf(b.getBlockPos()))<3,"Waiting for allowed fallback exit"))
                .thenExecute(()->{
                    MinecraftForge.EVENT_BUS.unregister(deny);
                    h.assertTrue(!p.blockPosition().equals(denied),"Natural walking bypassed the destination permission hook");
                    p.level().destroyBlock(a.getBlockPos(),true);
                }).thenSucceed();
    }
    private PortalGameTests() {}
}
