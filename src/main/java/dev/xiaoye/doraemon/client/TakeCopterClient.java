package dev.xiaoye.doraemon.client;

import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.network.GadgetNetwork;
import dev.xiaoye.doraemon.gravitypaint.GravityManager;
import dev.xiaoye.doraemon.gravitypaint.GravityDirectionUtil;
import net.minecraft.core.Direction;
import dev.xiaoye.doraemon.takecopter.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.HashMap;
import java.util.Map;

@Mod.EventBusSubscriber(modid = DoraemonGadgets.MOD_ID, value = Dist.CLIENT)
public final class TakeCopterClient {
    private static final Map<Integer, Long> POWERED_UNTIL = new HashMap<>();
    private static Object previousLevel;
    private static LocalPlayer previousPlayer;
    private static boolean lastPressed, predicted;
    private static int heartbeat;
    private static double predictedVelocity;
    private static Direction predictedGravity = Direction.DOWN;
    private static float lastStrafe, lastForward;

    @SubscribeEvent public static void input(MovementInputUpdateEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.getEntity() != mc.player || mc.player == null) return;
        LocalPlayer player = mc.player;
        if (previousLevel != mc.level || previousPlayer != player) {
            clear(); previousLevel = mc.level; previousPlayer = player;
        }
        boolean eligible = FlightConditions.canThrust(player);
        boolean pressed = eligible && mc.screen == null && mc.isWindowActive() && mc.options.keyJump.isDown();
        float strafe = pressed ? FlightPhysics.movementInput(event.getInput().leftImpulse) : 0;
        float forward = pressed ? FlightPhysics.movementInput(event.getInput().forwardImpulse) : 0;
        // Suppress vanilla jump AND the double-space creative-flight toggle while wearing
        // a copter on foot. An already flying creative player keeps native controls.
        if (eligible) event.getInput().jumping = false;
        if (pressed != lastPressed || strafe != lastStrafe || forward != lastForward || ++heartbeat >= FlightTuning.INPUT_HEARTBEAT_TICKS) {
            if (eligible || lastPressed) GadgetNetwork.input(pressed, player.level().dimension().location(), strafe, forward);
            lastPressed = pressed; heartbeat = 0;
            lastStrafe = strafe; lastForward = forward;
        }
        predicted = pressed;
        if (pressed) {
            predictedGravity = GravityManager.gravityOf(player);
            Vec3 current = GravityDirectionUtil.toLocal(player.getDeltaMovement(), predictedGravity);
            if (!player.onGround()) {
                var horizontal = FlightPhysics.horizontalBoost(current.x, current.z, strafe, forward, player.getYRot(), player.isSprinting());
                current = new Vec3(horizontal.x(), current.y, horizontal.z());
            }
            predictedVelocity = FlightPhysics.nextLiftVelocity(current.y, player.onGround(), player.verticalCollision && current.y > 0);
            player.setDeltaMovement(GravityDirectionUtil.toWorld(new Vec3(current.x, predictedVelocity, current.z), predictedGravity));
        }
    }
    @SubscribeEvent public static void endTick(TickEvent.PlayerTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || event.player != mc.player || !predicted) return;
        LocalPlayer player = mc.player;
        if (player == null || !FlightConditions.canThrust(player)) { predicted = false; return; }
        if (predictedGravity != GravityManager.gravityOf(player)) return;
        // Vanilla has now moved/collided and applied gravity. Restore the powered result
        // once per simulation tick; do not interfere with WASD, friction or collisions.
        if (player.verticalCollision) predictedVelocity = 0;
        Vec3 current = GravityDirectionUtil.toLocal(player.getDeltaMovement(), predictedGravity);
        player.setDeltaMovement(GravityDirectionUtil.toWorld(new Vec3(current.x, predictedVelocity, current.z), predictedGravity));
        if (predictedVelocity >= 0) {
            player.fallDistance = 0;
            var paint = GravityManager.peek(player);
            if (paint != null) paint.setFallDistance(0);
        }
    }
    public static void receive(GadgetNetwork.FlightState packet) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !mc.level.dimension().location().equals(packet.dimension())) return;
        if (packet.active()) POWERED_UNTIL.put(packet.entityId(), mc.level.getGameTime() + FlightTuning.INPUT_TIMEOUT_TICKS);
        else POWERED_UNTIL.remove(packet.entityId());
        if (mc.player != null && packet.entityId() == mc.player.getId() && packet.correctVelocity()
                && FlightConditions.canThrust(mc.player) && lastPressed == packet.active()
                && GravityManager.gravityOf(mc.player).ordinal() == packet.gravity()) {
            var gravity = GravityManager.gravityOf(mc.player);
            Vec3 current = GravityDirectionUtil.toLocal(mc.player.getDeltaMovement(), gravity);
            mc.player.setDeltaMovement(GravityDirectionUtil.toWorld(new Vec3(current.x, packet.velocity(), current.z), gravity));
        }
    }
    public static boolean isPowered(Entity entity) {
        if (entity == Minecraft.getInstance().player) return predicted;
        return POWERED_UNTIL.getOrDefault(entity.getId(), 0L) > entity.level().getGameTime();
    }
    @SubscribeEvent public static void tooltip(ItemTooltipEvent event) {
        if (TakeCopterData.isInstalled(event.getItemStack())) event.getToolTip().add(Component.translatable("tooltip.doraemon_gadgets.installed"));
    }
    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event) { clear(); }
    private static void clear() {
        POWERED_UNTIL.clear(); previousLevel = null; previousPlayer = null; lastPressed = false; predicted = false; heartbeat = 0;
        lastStrafe = 0; lastForward = 0;
    }
    private TakeCopterClient() {}
}
