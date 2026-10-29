package dev.xiaoye.doraemon.client.hirarimantle;

import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.hirarimantle.HirariMantleItem;
import dev.xiaoye.doraemon.network.MantleNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.HashMap;
import java.util.Map;

@Mod.EventBusSubscriber(modid = DoraemonGadgets.MOD_ID, value = Dist.CLIENT)
public final class MantleClient {
    private record Swing(InteractionHand hand, long start, int slot) {}
    private static final Map<Integer, Swing> SWINGS = new HashMap<>();
    private static final Map<Integer,Swing> PREDICTED=new HashMap<>();
    private static final java.util.Deque<LivingRender> RENDERING=new java.util.ArrayDeque<>();
    private record LivingRender(net.minecraft.world.entity.LivingEntity entity){}
    private static Object lastLevel;
    public static void predict(Player player,InteractionHand hand){
        if(player!=Minecraft.getInstance().player)return;
        var level=player.level();if(level!=lastLevel){SWINGS.clear();PREDICTED.clear();lastLevel=level;}
        var previous=PREDICTED.get(player.getId());
        if(previous!=null&&level.getGameTime()-previous.start<HirariMantleItem.COOLDOWN)return;
        var swing=new Swing(hand,level.getGameTime(),player.getInventory().selected);SWINGS.put(player.getId(),swing);PREDICTED.put(player.getId(),swing);
    }
    @SubscribeEvent public static void pre(net.minecraftforge.client.event.RenderLivingEvent.Pre<?,?> event){RENDERING.push(new LivingRender(event.getEntity()));}
    @SubscribeEvent public static void post(net.minecraftforge.client.event.RenderLivingEvent.Post<?,?> event){if(!RENDERING.isEmpty())RENDERING.pop();}

    public static void receive(MantleNetwork.Swing packet) {
        var level = Minecraft.getInstance().level;
        if (level == null || !level.dimension().location().equals(packet.dimension())) return;
        if (level != lastLevel) { SWINGS.clear();PREDICTED.clear();RENDERING.clear(); lastLevel = level; }
        if (!packet.active()) { SWINGS.remove(packet.playerId()); return; }
        if (!(level.getEntity(packet.playerId()) instanceof Player player)) return;
        var predicted=PREDICTED.get(player.getId());
        if(player==Minecraft.getInstance().player&&predicted!=null&&predicted.hand==packet.hand()
                &&predicted.slot==player.getInventory().selected&&level.getGameTime()-predicted.start<HirariMantleItem.COOLDOWN)return;
        SWINGS.put(packet.playerId(), new Swing(packet.hand(), level.getGameTime(), player.getInventory().selected));
        // The two-argument overload is cosmetic on the client and sends no duplicate input request.
        player.swing(packet.hand(), true);
    }
    public static void redirect(MantleNetwork.FireballDirection packet) {
        var level = Minecraft.getInstance().level;
        if (level == null || !level.dimension().location().equals(packet.dimension())) return;
        if (level.getEntity(packet.entityId()) instanceof net.minecraft.world.entity.projectile.AbstractHurtingProjectile shot
                && shot.getUUID().equals(packet.uuid())) {
            shot.setDeltaMovement(packet.velocity());
            shot.xPower = packet.power().x; shot.yPower = packet.power().y; shot.zPower = packet.power().z;
        }
    }
    public static float age(Player player,InteractionHand hand,float partialTick){
        var level=Minecraft.getInstance().level;if(player==null||level==null||level!=lastLevel)return -1;
        var swing=SWINGS.get(player.getId());
        if(swing==null||swing.hand!=hand||!(player.getItemInHand(hand).getItem() instanceof HirariMantleItem)
                ||hand==InteractionHand.MAIN_HAND&&player.getInventory().selected!=swing.slot)return -1;
        return level.getGameTime()-swing.start+partialTick;
    }
    public static float age(ItemStack stack,net.minecraft.world.item.ItemDisplayContext context,float partialTick){
        if(!(stack.getItem() instanceof HirariMantleItem))return -1;
        Player player=context.firstPerson()?Minecraft.getInstance().player:!RENDERING.isEmpty()&&RENDERING.peek().entity() instanceof Player p?p:null;
        if(player==null)return -1;
        var arm=context==net.minecraft.world.item.ItemDisplayContext.FIRST_PERSON_LEFT_HAND||context==net.minecraft.world.item.ItemDisplayContext.THIRD_PERSON_LEFT_HAND
                ?net.minecraft.world.entity.HumanoidArm.LEFT:net.minecraft.world.entity.HumanoidArm.RIGHT;
        return age(player,arm==player.getMainArm()?InteractionHand.MAIN_HAND:InteractionHand.OFF_HAND,partialTick);
    }
    public static void poseArms(net.minecraft.world.entity.LivingEntity entity,net.minecraft.client.model.HumanoidModel<?> model){
        if(!(entity instanceof Player player))return;
        for(var hand:InteractionHand.values()){
            float age=age(player,hand,Minecraft.getInstance().getFrameTime());if(age<0||age>=HirariMantleItem.WINDOW)continue;
            float phase=age/HirariMantleItem.WINDOW,open=(float)Math.sin(Math.PI*phase),sweep=phase*phase*(3-2*phase);
            boolean right=(hand==InteractionHand.MAIN_HAND)==(player.getMainArm()==net.minecraft.world.entity.HumanoidArm.RIGHT);
            var arm=right?model.rightArm:model.leftArm;int side=right?1:-1;
            arm.xRot=-.65F-.65F*open;arm.yRot=side*(.8F-1.6F*sweep);arm.zRot=side*(-.15F-.45F*open);
        }
    }
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        var level = Minecraft.getInstance().level;
        if (level == null || level != lastLevel) { SWINGS.clear();PREDICTED.clear();RENDERING.clear(); lastLevel = level; return; }
        PREDICTED.entrySet().removeIf(e->level.getGameTime()-e.getValue().start>=HirariMantleItem.COOLDOWN);
        RENDERING.clear();
        SWINGS.entrySet().removeIf(entry -> level.getGameTime() - entry.getValue().start >= HirariMantleItem.WINDOW
                || !(level.getEntity(entry.getKey()) instanceof Player player)
                || !(player.getItemInHand(entry.getValue().hand).getItem() instanceof HirariMantleItem)
                || entry.getValue().hand == InteractionHand.MAIN_HAND && player.getInventory().selected != entry.getValue().slot);
    }
    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event) { SWINGS.clear();PREDICTED.clear();RENDERING.clear(); lastLevel = null; }
    private MantleClient() {}
}
