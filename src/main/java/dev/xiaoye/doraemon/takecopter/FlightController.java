package dev.xiaoye.doraemon.takecopter;

import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.network.GadgetNetwork;
import dev.xiaoye.doraemon.gravitypaint.GravityManager;
import dev.xiaoye.doraemon.gravitypaint.GravityDirectionUtil;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Server owns the integrator; clients only send a button, never speed/acceleration. */
@Mod.EventBusSubscriber(modid = DoraemonGadgets.MOD_ID)
public final class FlightController {
    private static final Map<UUID, State> STATES = new HashMap<>();
    private static final class State {
        boolean pressed, active, wasGrounded;
        int lastInput = Integer.MIN_VALUE / 2;
        double velocity;
        Vec3 lastPosition;
        Direction gravity;
        float strafe, forward;
        State(ServerPlayer player) {
            lastPosition = player.position(); gravity = GravityManager.gravityOf(player); wasGrounded = player.onGround();
        }
    }
    public static void input(ServerPlayer player, boolean pressed, float strafe, float forward) {
        State state = STATES.computeIfAbsent(player.getUUID(), id -> new State(player));
        // Packet frequency cannot increase acceleration: this merely updates a latch.
        state.pressed = pressed && FlightConditions.canThrust(player);
        state.strafe = state.pressed ? FlightPhysics.movementInput(strafe) : 0;
        state.forward = state.pressed ? FlightPhysics.movementInput(forward) : 0;
        state.lastInput = player.tickCount;
    }
    @SubscribeEvent public static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        State state = STATES.computeIfAbsent(player.getUUID(), id -> new State(player));
        Direction gravity = GravityManager.gravityOf(player);
        Vec3 up = GravityDirectionUtil.up(gravity);
        double observedDisplacement = player.position().subtract(state.lastPosition).dot(up);
        state.lastPosition = player.position();
        if (state.gravity != gravity) {
            state.velocity = player.getDeltaMovement().dot(up);
            state.wasGrounded = false;
            observedDisplacement = 0;
            state.gravity = gravity;
        }
        boolean active = state.pressed && player.tickCount - state.lastInput <= FlightTuning.INPUT_TIMEOUT_TICKS
                && FlightConditions.canThrust(player);
        if (active) {
            // The first predicted movement may already have left the floor by the
            // time its input reaches us. Keep the previous grounded observation.
            double current = state.active ? state.velocity : (player.onGround() || state.wasGrounded ? 0 : FlightPhysics.coast(observedDisplacement));
            double next = FlightPhysics.nextLiftVelocity(current, player.onGround(), player.verticalCollision && current > 0);
            // Clip velocity at a solid ceiling; never accumulate hidden upward momentum.
            if (next > 0 && !player.level().noCollision(player, player.getBoundingBox().move(up.scale(next)))) next = 0;
            state.velocity = next;
            Vec3 motion = GravityDirectionUtil.toLocal(player.getDeltaMovement(), gravity);
            if (!player.onGround()) {
                var horizontal = FlightPhysics.horizontalBoost(motion.x, motion.z, state.strafe, state.forward, player.getYRot(), player.isSprinting());
                motion = new Vec3(horizontal.x(), motion.y, horizontal.z());
            }
            player.setDeltaMovement(GravityDirectionUtil.toWorld(new Vec3(motion.x, next, motion.z), gravity));
            // Successfully arresting a fall starts a new fall-distance segment.
            // Falling with insufficient braking still causes normal impact damage.
            if (next >= 0) {
                player.fallDistance = 0;
                var paint = GravityManager.peek(player);
                if (paint != null) paint.setFallDistance(0);
            }
            // Vanilla movement still validates position/collision. Clear ONLY its floating
            // counter for a currently validated powered player, not the global server rule.
            player.connection.aboveGroundTickCount = 0;
            player.connection.clientIsFloating = false;
            GadgetNetwork.state(player, true, next, true);
            if (dev.xiaoye.doraemon.equipment.GadgetDurability.flightTick(player)) {
                active = false;
                state.pressed = false;
                GadgetNetwork.state(player, false, next, true);
            }
        } else if (state.active) {
            // This is a single transition, not continued flight. Native gravity takes over.
            double next = FlightPhysics.coast(state.velocity);
            Vec3 motion = GravityDirectionUtil.toLocal(player.getDeltaMovement(), gravity);
            player.setDeltaMovement(GravityDirectionUtil.toWorld(new Vec3(motion.x, next, motion.z), gravity));
            GadgetNetwork.state(player, false, next, true);
        }
        state.active = active;
        state.wasGrounded = player.onGround();
        if (!FlightConditions.canThrust(player)) state.pressed = false;
    }
    private static void reset(ServerPlayer player) {
        STATES.remove(player.getUUID());
        GadgetNetwork.state(player, false, 0, false);
    }
    /** A tunnel translates position without creating acceleration or releasing held flight input. */
    public static void afterTunnelTravel(ServerPlayer player, Vec3 velocity) {
        State state = STATES.get(player.getUUID());
        if (state != null) {
            state.lastPosition = player.position();
            state.gravity = GravityManager.gravityOf(player);
            state.wasGrounded = false;
            state.velocity = velocity.dot(GravityDirectionUtil.up(state.gravity));
        }
    }
    public static boolean isThrusting(ServerPlayer player) {
        State state = STATES.get(player.getUUID());
        return state != null && state.active;
    }
    @SubscribeEvent public static void changedDimension(PlayerEvent.PlayerChangedDimensionEvent event) { if (event.getEntity() instanceof ServerPlayer player) reset(player); }
    @SubscribeEvent public static void respawn(PlayerEvent.PlayerRespawnEvent event) { if (event.getEntity() instanceof ServerPlayer player) reset(player); }
    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent event) { if (event.getEntity() instanceof ServerPlayer player) reset(player); }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event) { STATES.remove(event.getEntity().getUUID()); }
    @SubscribeEvent public static void death(LivingDeathEvent event) { if (event.getEntity() instanceof ServerPlayer player) reset(player); }
    @SubscribeEvent public static void stopped(ServerStoppedEvent event) { STATES.clear(); }
    @SubscribeEvent public static void tracking(PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof ServerPlayer viewer && event.getTarget() instanceof ServerPlayer subject) {
            State state = STATES.get(subject.getUUID());
            GadgetNetwork.stateTo(viewer, subject, state != null && state.active);
        }
    }
    private FlightController() {}
}
