package dev.xiaoye.doraemon.throughring;

import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.network.RingNetwork;
import dev.xiaoye.doraemon.registry.GadgetRegistry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.*;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.*;
import net.minecraftforge.fml.common.Mod;
import java.util.*;

/** A one-use token authorizes only the exact stack held when the item GUI was opened. */
@Mod.EventBusSubscriber(modid=DoraemonGadgets.MOD_ID)
public final class RingConfigService {
    private record Session(UUID token,InteractionHand hand,ItemStack stack,ItemStack snapshot,ResourceLocation dimension,int expires) {}
    private static final Map<UUID,Session> SESSIONS=new HashMap<>();
    public static void open(ServerPlayer p,InteractionHand hand) {
        var stack=p.getItemInHand(hand);
        if(!p.isAlive()||p.isSpectator()||!stack.is(GadgetRegistry.THROUGH_RING.get())||stack.getCount()!=1)return;
        var s=new Session(UUID.randomUUID(),hand,stack,stack.copy(),p.level().dimension().location(),p.tickCount+TunnelTuning.CONFIG_SESSION_TICKS);
        SESSIONS.put(p.getUUID(),s);RingNetwork.snapshot(p,s.token,RingSettings.depth(stack),true,false);
    }
    private static boolean valid(ServerPlayer p,Session s) {
        return p.isAlive()&&!p.isSpectator()&&p.tickCount<=s.expires&&p.level().dimension().location().equals(s.dimension)
                &&p.getItemInHand(s.hand)==s.stack&&s.stack.getCount()==1&&ItemStack.isSameItemSameTags(s.stack,s.snapshot);
    }
    public static void handle(ServerPlayer p,RingNetwork.Configure r) {
        var s=SESSIONS.get(p.getUUID());
        if(s==null||!s.token.equals(r.session()))return;
        SESSIONS.remove(p.getUUID());
        if(!r.save())return;
        if(!valid(p,s)) {RingNetwork.snapshot(p,s.token,0,false,false);return;}
        RingSettings.setDepth(s.stack,r.depth()); // Always clamp even forged negative/overflow-boundary packet integers.
        p.getInventory().setChanged();p.inventoryMenu.broadcastChanges();
        RingNetwork.snapshot(p,s.token,RingSettings.depth(s.stack),false,true);
    }
    @SubscribeEvent(priority=EventPriority.HIGH) public static void blockUse(PlayerInteractEvent.RightClickBlock e) {
        if(e.getEntity().isShiftKeyDown()&&e.getItemStack().is(GadgetRegistry.THROUGH_RING.get())) {
            if(e.getEntity() instanceof ServerPlayer p)open(p,e.getHand());
            e.setCanceled(true);e.setCancellationResult(InteractionResult.SUCCESS);
        }
    }
    @SubscribeEvent public static void tick(TickEvent.PlayerTickEvent e) {
        if(e.phase!=TickEvent.Phase.END||!(e.player instanceof ServerPlayer p))return;
        var s=SESSIONS.get(p.getUUID());
        if(s!=null&&!valid(p,s)) {SESSIONS.remove(p.getUUID());RingNetwork.snapshot(p,s.token,0,false,false);}
    }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent e) {SESSIONS.remove(e.getEntity().getUUID());}
    @SubscribeEvent public static void stopped(ServerStoppedEvent e) {SESSIONS.clear();}
    private RingConfigService() {}
}
