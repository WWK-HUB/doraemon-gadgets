package dev.xiaoye.doraemon.client.gravitypaint;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.xiaoye.doraemon.gravitypaint.GravityDirectionUtil;
import dev.xiaoye.doraemon.gravitypaint.GravityManager;
import dev.xiaoye.doraemon.gravitypaint.GravityPaintCache;
import dev.xiaoye.doraemon.gravitypaint.GravityPaintTuning;
import dev.xiaoye.doraemon.gravitypaint.GravityState;
import dev.xiaoye.doraemon.gravitypaint.PaintSurface;
import dev.xiaoye.doraemon.network.GravityPaintNetwork;
import dev.xiaoye.doraemon.mixin.GravityCameraAccessor;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.ViewportEvent;
import java.util.HashMap;
import java.util.Map;

/**
 * 客户端的重力油漆表现：主观「上」的平滑过渡、摄像机滚转、第三人称姿态与状态同步接收。
 *
 * <p>玩家的重力方向和切换脚点由服务端同步，本地只预测运动；镜头缓动不参与碰撞与瞄准。</p>
 */
public final class GravityPaintClient {
    /** entityId -> 当前渲染用的主观「上」方向（平滑过渡后的结果）。 */
    private static final Map<Integer, Vec3> SMOOTHED_UP = new HashMap<>();
    private static final Map<Integer, Transition> TRANSITIONS = new HashMap<>();
    private static final Map<Integer, PendingState> PENDING = new HashMap<>();
    private static ResourceLocation currentDimension;

    private record Transition(Vec3 from, Vec3 to, long began) {}
    private record PendingState(GravityPaintNetwork.GravityState packet, long receivedTick) {}

    /** 服务端同步来的实体主观重力状态。 */
    public static void receiveState(GravityPaintNetwork.GravityState packet) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || !minecraft.level.dimension().location().equals(packet.dimension())) return;
        syncDimension(minecraft);
        Entity entity = minecraft.level.getEntity(packet.entityId());
        if (entity == null) {
            PENDING.put(packet.entityId(), new PendingState(packet, minecraft.level.getGameTime()));
            return;
        }
        if (!entity.getUUID().equals(packet.entityUuid())) return;
        GravityState state = GravityManager.state(entity);
        if (!state.acceptServerSequence(packet.sequence())) return;
        var previousGravity = state.gravity();
        if (packet.unlocked()) {
            state.unlock();
        } else {
            PaintSurface surface = PaintSurface.of(packet.surfacePos(), GravityDirectionUtil.byOrdinal(packet.surfaceFace()));
            state.lock(surface);
        }
        if (entity instanceof Player player && previousGravity != state.gravity()) {
            // Do not derive a second foot conversion from a locally predicted position.
            player.setPos(packet.feet().x, packet.feet().y, packet.feet().z);
            player.xo = player.getX(); player.yo = player.getY(); player.zo = player.getZ();
            player.xOld = player.getX(); player.yOld = player.getY(); player.zOld = player.getZ();
            player.setDeltaMovement(packet.velocity());
            player.resetFallDistance();
            player.setOnGround(false);
        }
    }

    public static void receiveChunk(GravityPaintNetwork.PaintChunk packet) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || !minecraft.level.dimension().location().equals(packet.dimension())) return;
        syncDimension(minecraft);
        GravityPaintCache.putChunk(packet.dimension(), packet.chunkKey(), packet.entries());
    }

    public static void receivePaint(GravityPaintNetwork.PaintUpdate packet) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || !minecraft.level.dimension().location().equals(packet.dimension())) return;
        syncDimension(minecraft);
        GravityPaintCache.setMask(packet.dimension(), net.minecraft.core.BlockPos.of(packet.pos()), packet.mask());
    }

    /** 每帧按真实时间推进过渡；partialTick 是 tick 内进度，不能当作帧时长。 */
    public static void frame() {
        long now = System.nanoTime();
        Map<Integer, GravityState> states = GravityManager.clientStates();
        SMOOTHED_UP.keySet().removeIf(id -> !states.containsKey(id));
        TRANSITIONS.keySet().removeIf(id -> !states.containsKey(id));
        for (Map.Entry<Integer, GravityState> entry : states.entrySet()) {
            Vec3 target = GravityDirectionUtil.up(entry.getValue().gravity());
            int id = entry.getKey();
            Vec3 current = SMOOTHED_UP.getOrDefault(id, GravityDirectionUtil.WORLD_UP);
            Transition transition = TRANSITIONS.get(id);
            if (transition == null || transition.to().distanceToSqr(target) > 1.0E-8D) {
                transition = new Transition(current, target, now);
                TRANSITIONS.put(id, transition);
            }
            float progress = Math.min(1.0F, (float) (now - transition.began()) / GravityPaintTuning.CAMERA_TRANSITION_NANOS);
            float eased = progress * progress * (3.0F - 2.0F * progress);
            Vec3 smoothed = GravityDirectionUtil.approach(transition.from(), target, eased);
            SMOOTHED_UP.put(id, smoothed);
        }
    }

    /** 整个视角坐标系随主观上方旋转，包含正对墙面时无法仅靠滚转处理的情况。 */
    public static void cameraAngles(ViewportEvent.ComputeCameraAngles event) {
        Camera camera = event.getCamera();
        Entity entity = camera.getEntity();
        if (entity == null) return;
        Vec3 subjectUp = smoothedUp(entity);
        Vec3 physicalUp = GravityDirectionUtil.up(GravityManager.gravityOf(entity));
        if (subjectUp.distanceToSqr(GravityDirectionUtil.WORLD_UP) < 1.0E-8D
                && physicalUp.distanceToSqr(GravityDirectionUtil.WORLD_UP) < 1.0E-8D) return;
        double yaw = Math.toRadians(event.getYaw());
        double pitch = Math.toRadians(event.getPitch());
        Vec3 look = new Vec3(-Math.sin(yaw) * Math.cos(pitch), -Math.sin(pitch), Math.cos(yaw) * Math.cos(pitch));
        Vec3 right = new Vec3(-Math.cos(yaw), 0.0D, -Math.sin(yaw));
        Vec3 viewUp = right.cross(look);
        // Aim follows the physical frame immediately; only roll is eased, so the crosshair
        // and server ray agree throughout the transition and the eye never swings through walls.
        Vec3 rotatedLook = GravityDirectionUtil.toWorld(look, GravityManager.gravityOf(entity));
        Vec3 rotatedUp = GravityDirectionUtil.rotate(viewUp, subjectUp);
        float newYaw = rotatedLook.x * rotatedLook.x + rotatedLook.z * rotatedLook.z < 1.0E-8D
                ? event.getYaw() : (float) Math.toDegrees(Math.atan2(-rotatedLook.x, rotatedLook.z));
        float newPitch = (float) Math.toDegrees(-Math.asin(net.minecraft.util.Mth.clamp(rotatedLook.y, -1.0D, 1.0D)));
        double outYaw = Math.toRadians(newYaw);
        double outPitch = Math.toRadians(newPitch);
        Vec3 outLook = new Vec3(-Math.sin(outYaw) * Math.cos(outPitch), -Math.sin(outPitch), Math.cos(outYaw) * Math.cos(outPitch));
        Vec3 outRight = new Vec3(-Math.cos(outYaw), 0.0D, -Math.sin(outYaw));
        Vec3 outUp = outRight.cross(outLook);
        event.setYaw(newYaw);
        event.setPitch(newPitch);
        event.setRoll(event.getRoll() + GravityDirectionUtil.cameraRoll(rotatedUp, outUp, outRight));
        if (entity instanceof Player player) {
            Vec3 feet = new Vec3(player.xo + (player.getX() - player.xo) * event.getPartialTick(),
                    player.yo + (player.getY() - player.yo) * event.getPartialTick(),
                    player.zo + (player.getZ() - player.zo) * event.getPartialTick());
            GravityCameraAccessor accessor = (GravityCameraAccessor) camera;
            float eyeHeight = net.minecraft.util.Mth.lerp((float) event.getPartialTick(),
                    accessor.doraemon$getEyeHeightOld(), accessor.doraemon$getEyeHeight());
            Vec3 eye = feet.add(physicalUp.scale(eyeHeight));
            accessor.doraemon$setRotation(newYaw, newPitch);
            accessor.doraemon$setPosition(eye.x, eye.y, eye.z);
            if (!Minecraft.getInstance().options.getCameraType().isFirstPerson()) {
                double zoom = accessor.doraemon$getMaxZoom(4.0D);
                accessor.doraemon$move(-zoom, 0.0D, 0.0D);
            }
        }
    }

    /** 第三人称玩家姿态：让模型相对当前主观地面上「站直」。 */
    public static void rotatePlayerPose(Player player, PoseStack pose) {
        Vec3 up = smoothedUp(player);
        if (up.distanceToSqr(GravityDirectionUtil.WORLD_UP) < 1.0E-8D) return;
        pose.mulPose(GravityDirectionUtil.modelRotation(up));
    }

    /** 掉落物姿态：让物品像落在地面上一样贴在油漆面上。 */
    public static void rotateItemPose(ItemEntity item, PoseStack pose) {
        Vec3 up = smoothedUp(item);
        if (up.distanceToSqr(GravityDirectionUtil.WORLD_UP) < 1.0E-8D) return;
        pose.mulPose(GravityDirectionUtil.modelRotation(up));
    }

    private static Vec3 smoothedUp(Entity entity) {
        if (entity == null) return GravityDirectionUtil.WORLD_UP;
        Vec3 up = SMOOTHED_UP.get(entity.getId());
        if (up != null) return up;
        return GravityDirectionUtil.up(GravityManager.gravityOf(entity));
    }

    /** 客户端每 tick：维护维度缓存与实体状态的生命周期。 */
    public static void tick(Minecraft minecraft) {
        if (minecraft.level == null) {
            GravityPaintCache.clear();
            SMOOTHED_UP.clear();
            TRANSITIONS.clear();
            PENDING.clear();
            currentDimension = null;
            GravityManager.forgetAll(true);
            return;
        }
        syncDimension(minecraft);
        long tick = minecraft.level.getGameTime();
        PENDING.entrySet().removeIf(entry -> {
            if (tick - entry.getValue().receivedTick() > 200) return true;
            if (minecraft.level.getEntity(entry.getKey()) == null) return false;
            receiveState(entry.getValue().packet());
            return true;
        });
    }

    private static void syncDimension(Minecraft minecraft) {
        ResourceLocation dimension = minecraft.level.dimension().location();
        if (!dimension.equals(currentDimension)) {
            SMOOTHED_UP.clear();
            TRANSITIONS.clear();
            PENDING.clear();
            GravityManager.forgetAll(true);
            currentDimension = dimension;
        }
        GravityPaintCache.setDimension(dimension);
    }

    public static void forget(Entity entity) {
        SMOOTHED_UP.remove(entity.getId());
        TRANSITIONS.remove(entity.getId());
        GravityManager.forget(entity);
    }

    public static void clear() {
        GravityPaintCache.clear();
        SMOOTHED_UP.clear();
        TRANSITIONS.clear();
        PENDING.clear();
        currentDimension = null;
        GravityManager.forgetAll(true);
    }

    private GravityPaintClient() {}
}
