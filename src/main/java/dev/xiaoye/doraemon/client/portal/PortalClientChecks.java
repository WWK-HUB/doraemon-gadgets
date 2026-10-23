package dev.xiaoye.doraemon.client.portal;

import com.mojang.logging.LogUtils;
import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.anywheredoor.*;
import dev.xiaoye.doraemon.registry.GadgetRegistry;
import dev.xiaoye.doraemon.throughring.*;
import net.minecraft.client.*;
import net.minecraft.core.*;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.nio.file.*;

/** Opt-in real-client fixture. Run only against the disposable portal-client test world. */
@Mod.EventBusSubscriber(modid=DoraemonGadgets.MOD_ID,value=Dist.CLIENT)
public final class PortalClientChecks {
    private static int ticks,stage=-1;
    private static long began,frameBase;
    private static boolean capture,initialized,ready;
    private static final java.util.List<Long> timings=new java.util.ArrayList<>();
    private static boolean walking,changed,observedNether;
    private static int failures,executed;
    private static final String[] NAMES={"ring-front","ring-parallax","ring-reverse","door-near","door-far","door-nether","door-nether-reverse",
            "ring-floor","ring-ceiling","ring-thick","door-turned","door-walk","live-block-and-lease","resource-reload","nether-walk-back"};
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        if(!Boolean.getBoolean("doraemon.portalChecks")||event.phase!=TickEvent.Phase.END)return;
        var mc=Minecraft.getInstance();
        if(mc.level==null||mc.player==null||mc.getSingleplayerServer()==null)return;
        if(!mc.gameDirectory.toPath().toAbsolutePath().normalize().endsWith(Path.of("build","portal-client")))
            throw new IllegalStateException("Portal client checks require the disposable build/portal-client directory");
        mc.options.pauseOnLostFocus=false;
        if(++ticks<100)return;
        if(!initialized) {initialized=true;stage=Math.max(0,Math.min(NAMES.length-1,Integer.getInteger("doraemon.portalChecks.startStage",0)))-1;next();return;}
        if(stage>=NAMES.length||!ready)return;
        if(walking) {
            // Minecraft releases all key mappings when a dimension/level is installed.
            // Keep the simulated input held across the fixture's initial world switch.
            mc.options.keyUp.setDown(true);
            if(stage==14&&mc.level.dimension().equals(Level.NETHER))observedNether=true;
            boolean arrived=stage==14?observedNether&&mc.level.dimension().equals(Level.OVERWORLD)&&mc.player.getX()<2000:
                    stage==6?mc.level.dimension().equals(Level.NETHER):mc.player.getX()>8000;
            if(arrived) {
                walking=false;mc.options.keyUp.setDown(false);
                LogUtils.getLogger().info("PORTAL_CHECK natural walking arrived dimension={} position={}",mc.level.dimension().location(),mc.player.position());
                mc.getSingleplayerServer().execute(()->{
                    var player=mc.getSingleplayerServer().getPlayerList().getPlayers().get(0);
                    player.teleportTo(player.serverLevel(),stage==14?1000.5:8192.5,120,stage==14?997:8195,stage==14?0:180,5);
                    mc.execute(PortalClientChecks::setupComplete);
                });
            } else if(System.nanoTime()-began>20_000_000_000L) {
                walking=false;failures++;mc.options.keyUp.setDown(false);LogUtils.getLogger().error("PORTAL_CHECK natural walking failed position={}",mc.player.position());capture=true;
            }
            return;
        }
        if(PortalRenderer.lastRenderNanos>0)timings.add(PortalRenderer.lastRenderNanos);
        if(System.nanoTime()-began>35_000_000_000L) {
            failures++;
            LogUtils.getLogger().error("PORTAL_CHECK timeout {} scene={} frames={}",NAMES[stage],PortalClient.scene!=null,PortalRenderer.renderedFrames-frameBase);
            capture=true;
        }
        if(stage==12&&!changed&&System.nanoTime()-began>6_000_000_000L) {
            changed=true;mc.getSingleplayerServer().execute(()->mc.getSingleplayerServer().overworld()
                    .setBlockAndUpdate(new BlockPos(8192,121,8198),Blocks.EMERALD_BLOCK.defaultBlockState()));
        }
        if(System.nanoTime()-began>(stage==12?16_000_000_000L:3_000_000_000L)&&PortalRenderer.renderedFrames-frameBase>=80&&PortalClient.scene!=null&&PortalClient.scene.meshes.size()>=5)capture=true;
        if(ticks%4==0)mc.getSingleplayerServer().execute(()->{
            for(var level:mc.getSingleplayerServer().getAllLevels())for(var entity:level.getAllEntities())
                if(entity!=null&&entity.getTags().contains("portal-fixture-cow")) {
                    double x=entity.getPersistentData().getDouble("FixtureX");
                    entity.setPos(x+Math.sin(level.getGameTime()*.1)*1.2,120,entity.getZ());
                }
        });
    }
    @SubscribeEvent public static void render(RenderLevelStageEvent event) {
        if(!capture||event.getStage()!=RenderLevelStageEvent.Stage.AFTER_LEVEL)return;
        capture=false;
        executed++;
        try {
            var mc=Minecraft.getInstance();var folder=mc.gameDirectory.toPath().resolve("screenshots");Files.createDirectories(folder);
            if(stage==12) {
                boolean live=PortalClient.scene!=null&&PortalClient.scene.level.getBlockState(new BlockPos(8192,121,8198)).is(Blocks.EMERALD_BLOCK);
                if(!live)failures++;
                LogUtils.getLogger().info("PORTAL_CHECK remote block update and >12-second ticket renewal passed={}",live);
            }
            try(var image=Screenshot.takeScreenshot(mc.getMainRenderTarget())) {image.writeToFile(folder.resolve(NAMES[stage]+".png"));}
            if(PortalRenderer.target!=null)try(var image=Screenshot.takeScreenshot(PortalRenderer.target)) {
                image.writeToFile(folder.resolve(NAMES[stage]+"-remote.png"));
                int red=0;
                for(int x=image.getWidth()/3;x<image.getWidth()*2/3;x++)for(int y=image.getHeight()/3;y<image.getHeight()*2/3;y++) {
                    int pixel=image.getPixelRGBA(x,y),r=pixel&255,g=pixel>>8&255,b=pixel>>16&255;
                    if(r>80&&r>g*1.4&&r>b*1.4)red++;
                }
                LogUtils.getLogger().info("PORTAL_CHECK scene markerPixels={} target={}",red,PortalClient.scene==null?null:PortalClient.scene.start.connection().target());
            }
            LogUtils.getLogger().info("PORTAL_CHECK captured {} frames={} meshes={} actors={}",NAMES[stage],PortalRenderer.renderedFrames-frameBase,
                    PortalClient.scene==null?0:PortalClient.scene.meshes.size(),PortalClient.scene==null?0:PortalClient.scene.actors.size());
            timings.sort(Long::compare);
            LogUtils.getLogger().info("PORTAL_CHECK cost medianMs={} p95Ms={} vertexBytes={} framebuffer={}x{}",
                    timings.isEmpty()?0:timings.get(timings.size()/2)/1_000_000D,
                    timings.isEmpty()?0:timings.get(Math.min(timings.size()-1,(int)(timings.size()*.95)))/1_000_000D,
                    PortalClient.scene==null?0:PortalClient.scene.meshes.values().stream().mapToLong(m->m.vertexBytes).sum(),
                    PortalRenderer.target==null?0:PortalRenderer.target.width,PortalRenderer.target==null?0:PortalRenderer.target.height);
            next();
        }catch(java.io.IOException e){throw new RuntimeException(e);}
    }
    private static void next() {
        stage++;ready=false;changed=false;observedNether=false;timings.clear();
        if(stage>=NAMES.length) {
            LogUtils.getLogger().info("PORTAL_CHECK fixtures finished cases={} failures={}",executed,failures);
            Minecraft.getInstance().execute(()->{
                if(failures>0)Minecraft.getInstance().delayCrash(net.minecraft.CrashReport.forThrowable(
                        new AssertionError(failures+" portal client checks failed"),"Portal client regression checks"));
                else Minecraft.getInstance().stop();
            });return;
        }
        var mc=Minecraft.getInstance();var server=mc.getSingleplayerServer();
        final int currentStage=stage;
        PortalClient.reset(true);
        server.execute(()->{
            var player=server.getPlayerList().getPlayers().get(0);var level=server.overworld();
            player.setGameMode(GameType.CREATIVE);level.setDayTime(6000);
            level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false,server);
            if(stage==0) {
                for(var world:server.getAllLevels()) {
                    var removals=new java.util.ArrayList<net.minecraft.world.entity.Entity>();
                    for(var entity:world.getAllEntities())if(entity!=null&&entity.getTags().contains("portal-fixture-cow"))removals.add(entity);
                    removals.forEach(net.minecraft.world.entity.Entity::discard);
                }
                clearRings(level);
                level.destroyBlock(new BlockPos(1000,120,1000),false);
                arena(level,1000);arena(level,1016);
                for(int x=999;x<=1001;x++)for(int y=120;y<=123;y++)level.setBlockAndUpdate(new BlockPos(x,y,1000),Blocks.STONE.defaultBlockState());
                player.teleportTo(level,1000.5,120,997,0,10);
                var tunnel=TunnelService.place(player,new TunnelEnd(new Vec3(1000.5,121,1000),Direction.NORTH),GadgetRegistry.THROUGH_RING.get().getDefaultInstance());
                if(tunnel==null)throw new IllegalStateException("Ring fixture placement failed");
                marker(level,1000,1006);cow(level,1000.5,1005);
            } else if(stage==1)player.teleportTo(level,1001.1,120,997.8,12,12);
            else if(stage==2)player.teleportTo(level,1000.5,120,1004,180,10);
            else {
                if(stage==3)clearRings(level);
                int remote=stage==3?1016:8192;
                ServerLevel destination=stage>=5?server.getLevel(Level.NETHER):level;
                if(currentStage==6) {
                    player.teleportTo(level,1000.5,120,997,0,0);
                    mc.execute(()->{setupComplete();walking=true;mc.options.keyUp.setDown(true);});return;
                }
                if(currentStage>=7&&currentStage<=9) {
                    arena(level,1000);clearRings(level);level.destroyBlock(new BlockPos(1000,120,1000),false);
                    Direction normal=currentStage==7?Direction.UP:currentStage==8?Direction.DOWN:Direction.NORTH;
                    Vec3 center;
                    if(currentStage==9) {
                        for(int x=999;x<=1001;x++)for(int y=120;y<=123;y++)for(int z=1000;z<1005;z++)
                            level.setBlockAndUpdate(new BlockPos(x,y,z),Blocks.STONE.defaultBlockState());
                        center=new Vec3(1000.5,121,1000);marker(level,1000,1010);cow(level,1000.5,1009);
                        player.teleportTo(level,1000.5,120,997,0,10);
                    } else {
                        for(int x=999;x<=1001;x++)for(int z=999;z<=1001;z++)
                            level.setBlockAndUpdate(new BlockPos(x,123,z),Blocks.STONE.defaultBlockState());
                        center=new Vec3(1000.5,currentStage==7?124:123,1000.5);
                        level.setBlockAndUpdate(new BlockPos(1000,120,1000),Blocks.REDSTONE_BLOCK.defaultBlockState());
                        level.setBlockAndUpdate(new BlockPos(1000,127,1000),Blocks.GOLD_BLOCK.defaultBlockState());
                        if(currentStage==7) {player.teleportTo(level,1000.5,126,1000.5,0,90);player.getAbilities().flying=true;player.onUpdateAbilities();}
                        else {player.getAbilities().flying=false;player.onUpdateAbilities();player.teleportTo(level,1000.5,120,1000.5,0,-90);}
                    }
                    var tunnel=TunnelService.place(player,new TunnelEnd(center,normal),GadgetRegistry.THROUGH_RING.get().getDefaultInstance());
                    if(tunnel==null)throw new IllegalStateException("Oriented ring fixture failed "+NAMES[currentStage]);
                    mc.execute(PortalClientChecks::setupComplete);return;
                }
                if(currentStage>=10) {
                    player.getAbilities().flying=false;player.onUpdateAbilities();
                    if(currentStage==14) {
                        var nether=server.getLevel(Level.NETHER);arena(level,1000);arena(nether,8192);
                        var a=door(level,new BlockPos(1000,120,1000),Direction.NORTH,player);
                        var b=door(nether,new BlockPos(8192,120,8192),Direction.SOUTH,player);DoorPairService.connect(a,b);
                        player.teleportTo(nether,8192.5,120,8195,180,0);
                        mc.execute(()->{setupComplete();walking=true;mc.options.keyUp.setDown(true);});return;
                    }
                    clearRings(level);arena(level,1000);arena(level,8192);marker(level,8192,8198);cow(level,8192.5,8197);
                    var a=door(level,new BlockPos(1000,120,1000),currentStage==10?Direction.EAST:Direction.NORTH,player);
                    var b=door(level,new BlockPos(8192,120,8192),Direction.SOUTH,player);DoorPairService.connect(a,b);
                    player.teleportTo(level,currentStage==10?1003.5:1000.5,120,currentStage==10?1000.5:997,currentStage==10?90:0,0);
                    if(currentStage==11)mc.execute(()->{setupComplete();walking=true;mc.options.keyUp.setDown(true);});
                    else if(currentStage==13)mc.execute(()->mc.reloadResourcePacks().thenRunAsync(PortalClientChecks::setupComplete,mc));
                    else mc.execute(PortalClientChecks::setupComplete);
                    return;
                }
                arena(level,1000);arena(destination,remote);marker(destination,remote,remote+6);cow(destination,remote+.5,remote+5);
                var a=door(level,new BlockPos(1000,120,1000),Direction.NORTH,player);
                var b=door(destination,new BlockPos(remote,120,remote),Direction.SOUTH,player);
                DoorPairService.connect(a,b);
                player.teleportTo(level,1000.5,120,997,0,5);
            }
            LogUtils.getLogger().info("PORTAL_CHECK setup {}",NAMES[stage]);
            mc.execute(PortalClientChecks::setupComplete);
        });
    }
    private static void setupComplete() {began=System.nanoTime();frameBase=PortalRenderer.renderedFrames;ready=true;}
    private static void clearRings(ServerLevel level) {
        for(var t:TunnelData.get(level).all()) {
            TunnelData.get(level).retire(t.id());
            for(boolean side:new boolean[]{false,true}) {var e=level.getEntity(t.entityId(side));if(e!=null)e.discard();}
        }
    }
    private static void arena(ServerLevel level,int center) {
        for(int cx=(center-18)>>4;cx<=(center+18)>>4;cx++)for(int cz=(center-18)>>4;cz<=(center+18)>>4;cz++)level.getChunk(cx,cz);
        for(int x=center-14;x<=center+14;x++)for(int z=center-14;z<=center+14;z++) {
            level.setBlock(new BlockPos(x,119,z),Blocks.GRASS_BLOCK.defaultBlockState(),3);
            for(int y=120;y<128;y++)level.setBlock(new BlockPos(x,y,z),Blocks.AIR.defaultBlockState(),3);
        }
        level.setBlockAndUpdate(new BlockPos(center-2,120,center-7),Blocks.LAPIS_BLOCK.defaultBlockState());
    }
    private static void marker(ServerLevel level,int x,int z) {
        for(int y=120;y<124;y++)level.setBlockAndUpdate(new BlockPos(x,y,z),Blocks.REDSTONE_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(new BlockPos(x+2,120,z-1),Blocks.GOLD_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(new BlockPos(x-2,120,z+1),Blocks.DIAMOND_BLOCK.defaultBlockState());
    }
    private static void cow(ServerLevel level,double x,double z) {
        var cow=EntityType.COW.create(level);cow.setNoAi(true);cow.setInvulnerable(true);cow.setPos(x,120,z);cow.addTag("portal-fixture-cow");
        cow.getPersistentData().putDouble("FixtureX",x);level.addFreshEntity(cow);
    }
    private static AnywhereDoorBlockEntity door(ServerLevel level,BlockPos pos,Direction facing,ServerPlayer player) {
        var previous=AnywhereDoorBlock.at(level,pos);if(previous!=null)DoorPairService.erase(previous);
        var state=GadgetRegistry.ANYWHERE_DOOR_BLOCK.get().defaultBlockState().setValue(AnywhereDoorBlock.FACING,facing);
        level.setBlockAndUpdate(pos,state);level.setBlockAndUpdate(pos.above(),state.setValue(AnywhereDoorBlock.HALF,DoubleBlockHalf.UPPER));
        var d=AnywhereDoorBlock.at(level,pos);d.placed(player.getUUID(),GadgetRegistry.ANYWHERE_DOOR.get().getDefaultInstance());return d;
    }
    private PortalClientChecks() {}
}
