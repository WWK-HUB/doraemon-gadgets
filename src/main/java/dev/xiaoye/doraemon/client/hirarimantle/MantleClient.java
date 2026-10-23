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
    private static Object lastLevel;
    public static void receive(MantleNetwork.Swing packet) {
        var level = Minecraft.getInstance().level;
        if (level == null || !level.dimension().location().equals(packet.dimension())) return;
        if (level != lastLevel) { SWINGS.clear(); lastLevel = level; }
        if (!packet.active()) { SWINGS.remove(packet.playerId()); return; }
        if (!(level.getEntity(packet.playerId()) instanceof Player player)) return;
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
    public static float age(ItemStack stack, float partialTick) {
        var level = Minecraft.getInstance().level;
        if (level == null || level != lastLevel) return -1;
        for (var entry : SWINGS.entrySet()) {
            var swing = entry.getValue();
            if (level.getEntity(entry.getKey()) instanceof Player player && player.getItemInHand(swing.hand) == stack)
                return level.getGameTime() - swing.start + partialTick;
        }
        return -1;
    }
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        var level = Minecraft.getInstance().level;
        if (level == null || level != lastLevel) { SWINGS.clear(); lastLevel = level; return; }
        SWINGS.entrySet().removeIf(entry -> level.getGameTime() - entry.getValue().start >= HirariMantleItem.WINDOW
                || !(level.getEntity(entry.getKey()) instanceof Player player)
                || !(player.getItemInHand(entry.getValue().hand).getItem() instanceof HirariMantleItem)
                || entry.getValue().hand == InteractionHand.MAIN_HAND && player.getInventory().selected != entry.getValue().slot);
    }
    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event) { SWINGS.clear(); lastLevel = null; }
    private MantleClient() {}
}
