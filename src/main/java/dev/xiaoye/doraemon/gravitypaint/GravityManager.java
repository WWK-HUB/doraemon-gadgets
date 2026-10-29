package dev.xiaoye.doraemon.gravitypaint;

import dev.xiaoye.doraemon.network.GravityPaintNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 主观重力的状态机：判断当前支撑面、维护表面锁定、在合适的时机切换或恢复普通重力。
 *
 * <p>玩家和掉落物共用这一套判断；客户端与专用服务器各自持有一份状态表，
 * 因为客户端要立即做出预测，而油漆数据本身由服务端同步。</p>
 */
public final class GravityManager {
    private static final String ENTITY_GRAVITY_KEY = "doraemon_gadgets_gravity_paint";
    /** 服务端状态：按玩家/实体 UUID（同一 UUID 的客户端实体在单人游戏里也存在，所以两张表分开）。 */
    private static final Map<UUID, GravityState> SERVER_STATES = new HashMap<>();
    /** 客户端状态：按实体 ID（渲染与本地预测都按 ID 取）。 */
    private static final Map<Integer, GravityState> CLIENT_STATES = new HashMap<>();
    /** 搜索范围：以包围盒外扩这么多格内的方块都可能成为支撑面。 */
    private static final double SEARCH_RANGE = 1.0D;

    public static GravityState state(Entity entity) {
        return entity.level().isClientSide()
                ? CLIENT_STATES.computeIfAbsent(entity.getId(), key -> new GravityState())
                : SERVER_STATES.computeIfAbsent(entity.getUUID(), key -> restoreEntityState(entity));
    }

    /** Teleport displacement is never subjective falling or copter acceleration. */
    public static void afterTravel(ServerPlayer player, boolean resetFall) {
        GravityState state = state(player);
        state.setServerPosition(player.position());
        state.setBlockedMask(0);
        if (resetFall) state.setFallDistance(0);
        saveEntityState(player, state);
        GravityPaintNetwork.gravityState(player);
    }

    private static GravityState restoreEntityState(Entity entity) {
        GravityState state = new GravityState();
        if (entity instanceof ItemEntity || entity instanceof Player) {
            CompoundTag data = entity.getPersistentData();
            if (data.contains(ENTITY_GRAVITY_KEY, 10)) {
                CompoundTag saved = data.getCompound(ENTITY_GRAVITY_KEY);
                if (saved.contains("Dimension", 8)
                        && !saved.getString("Dimension").equals(entity.level().dimension().location().toString())) {
                    data.remove(ENTITY_GRAVITY_KEY);
                    return state;
                }
                if (saved.contains("Face", 3) && saved.contains("Pos", 4)) {
                    state.lock(PaintSurface.of(BlockPos.of(saved.getLong("Pos")),
                            GravityDirectionUtil.byOrdinal(saved.getInt("Face"))));
                }
            }
        }
        return state;
    }

    private static void saveEntityState(Entity entity, GravityState state) {
        CompoundTag data = entity.getPersistentData();
        if (!state.locked()) {
            data.remove(ENTITY_GRAVITY_KEY);
            return;
        }
        CompoundTag saved = new CompoundTag();
        saved.putLong("Pos", state.surface().pos().asLong());
        saved.putInt("Face", state.surface().face().ordinal());
        saved.putString("Dimension", entity.level().dimension().location().toString());
        data.put(ENTITY_GRAVITY_KEY, saved);
    }

    /** 只读查询：没有状态时返回 null（常见于客户端上其他玩家还没收到同步）。 */
    public static GravityState peek(Entity entity) {
        return entity.level().isClientSide()
                ? CLIENT_STATES.get(entity.getId())
                : SERVER_STATES.get(entity.getUUID());
    }

    /** 只读查询当前主观重力方向。 */
    public static Direction gravityOf(Entity entity) {
        GravityState state = peek(entity);
        return state == null ? Direction.DOWN : state.gravity();
    }

    public static void forget(Entity entity) {
        if (entity.level().isClientSide()) CLIENT_STATES.remove(entity.getId());
        else SERVER_STATES.remove(entity.getUUID());
    }

    public static void forgetAll(boolean clientSide) {
        if (clientSide) CLIENT_STATES.clear(); else SERVER_STATES.clear();
    }

    public static void clearForTransfer(Player player) {
        player.getPersistentData().remove(ENTITY_GRAVITY_KEY);
        forget(player);
        player.setPos(player.getX(), player.getY(), player.getZ());
        player.resetFallDistance();
    }

    /** 服务端状态变化后用于同步的遍历。 */
    public static Map<UUID, GravityState> serverStates() { return SERVER_STATES; }

    /** 客户端渲染遍历用。 */
    public static Map<Integer, GravityState> clientStates() { return CLIENT_STATES; }

    // ------------------------------------------------------------------ 玩家

    /**
     * 玩家每 tick 的入口，跑在 mixin 的 travel 头部。
     *
     * <p>无论当前重力是不是普通重力，都会刷新一次表面状态，这样站在刷了油漆的普通地面上
     * 也能锁住支撑面，走出边缘时不会在 DOWN / 侧向之间反复抖动。</p>
     *
     * @return true 表示本 tick 的移动已由重力油漆接管
     */
    public static boolean travel(LivingEntity entity, Vec3 input) {
        if (!(entity instanceof Player player) || !entity.isControlledByLocalInstance()) return false;
        GravityState state = state(entity);
        if (!vanillaCanMove(player)) {
            if (!player.level().isClientSide() && state.locked()) release(player, state);
            return false;
        }
        // The server changes the foot coordinate and direction together. Client movement
        // predicts velocity only; acquiring/releasing a different frame is never predicted.
        if (!player.level().isClientSide()) update(player, state);
        if (!state.tilted()) return false;
        if (player.getAbilities().flying) GravityPlayerPhysics.fly(player, state, input);
        else if (player.isFallFlying()) GravityPlayerPhysics.glide(player, state);
        else GravityPlayerPhysics.apply(player, state, input);
        return true;
    }

    /** 服务端在接收位置更新后复核当前支撑面，并把结果同步给客户端。 */
    public static void serverPlayerTick(Player player) {
        GravityState state = state(player);
        PaintSurface before = state.surface();
        Direction previousGravity = state.gravity();
        if (!vanillaCanMove(player)) {
            if (state.locked()) release(player, state);
        } else {
            update(player, state);
        }
        if (!java.util.Objects.equals(before, state.surface())) saveEntityState(player, state);
        if (previousGravity != state.gravity() && player instanceof ServerPlayer server && server.connection != null) {
            // State must precede the teleport, so its coordinates are interpreted in the new frame.
            GravityPaintNetwork.gravityState(player);
            server.connection.teleport(player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot());
            dev.xiaoye.doraemon.takecopter.FlightController.afterTunnelTravel(server, player.getDeltaMovement());
        }
        if (player instanceof ServerPlayer serverPlayer && state.tilted()) {
            // 原版飞行检测只认可世界 Y 方向的地面；主观墙面/天花板另由服务器的表面校验负责。
            serverPlayer.connection.clientIsFloating = false;
            serverPlayer.connection.aboveGroundTickCount = 0;
        }
        updateServerFall(player, state);
    }

    private static void updateServerFall(Player player, GravityState state) {
        if (!state.tilted() || !state.locked() || player.getAbilities().flying || player.isFallFlying()) {
            state.setServerPosition(null);
            state.setFallDistance(0);
            return;
        }
        Vec3 current = player.position();
        Vec3 previous = state.serverPosition();
        if (previous != null) {
            double movedAlong = current.subtract(previous).dot(state.down());
            if (player.hasEffect(net.minecraft.world.effect.MobEffects.SLOW_FALLING)
                    || player.hasEffect(net.minecraft.world.effect.MobEffects.LEVITATION))
                state.setFallDistance(0.0F);
            else if (movedAlong > 0.0D) state.addFall(movedAlong);
            double gap = state.surface().gap(player.getBoundingBox());
            if (gap <= GravityPaintTuning.CONTACT_EPS && state.fallDistance() > 0.0F) {
                GravityPlayerPhysics.land(player, state, state.fallDistance());
                state.setFallDistance(0.0F);
            }
        }
        // 原版 move() 按世界 Y 结算，始终把它清零；真实落距保存在 GravityState。
        player.resetFallDistance();
        state.setServerPosition(current);
    }

    /** 旁观、坐骑、睡眠和水中等状态交还原版运动；飞行保留主观重力坐标系。 */
    private static boolean vanillaCanMove(Player player) {
        return !player.isSpectator() && !player.isPassenger() && !player.isSleeping() && !player.isDeadOrDying()
                && !player.isInWater() && !player.isInLava() && !player.isSwimming();
    }

    // ------------------------------------------------------------ 掉落物

    /**
     * 掉落物每 tick 的入口，跑在 mixin 的 tick 头部。
     *
     * @return true 表示本 tick 的物理已由重力油漆接管
     */
    public static boolean itemTick(ItemEntity item) {
        if (item.isRemoved() || item.getItem().isEmpty()) return false;
        GravityState state = state(item);
        PaintSurface before = state.surface();
        update(item, state);
        if (!java.util.Objects.equals(before, state.surface()) && !item.level().isClientSide()) {
            saveEntityState(item, state);
            GravityPaintNetwork.gravityState(item);
        }
        if (!state.tilted()) return false;
        GravityItemPhysics.tick(item, state);
        return true;
    }

    // ------------------------------------------------------------ 表面判断

    /** 刷新状态：锁定仍然有效就保持，否则尝试吸附新表面，再否则恢复普通重力。 */
    public static void update(Entity entity, GravityState state) {
        // 先检查真正撞到的转角；路径末端也可能同时失去旧面并碰到新面。
        if (state.locked() && switchTo(entity, state, true)) return;
        if (state.locked()) {
            Vec3 center = entity.getBoundingBox().getCenter();
            // Hand over at the foot's edge, rather than waiting for KEEP_MARGIN to expire.
            if (!state.surface().overlaps(new AABB(center, center).inflate(1.0E-6D), GravityPaintTuning.SWITCH_MARGIN)) {
                if (continueSurface(entity, state) || wrapCorner(entity, state)) return;
            }
        }
        if (state.locked() && stillSupported(entity, state)) return;
        if (state.locked() && continueSurface(entity, state)) return;
        if (switchTo(entity, state, false)) return;
        if (state.locked()) release(entity, state);
    }

    /** Continue across coplanar paint or a connected one-block step, without moving airborne feet. */
    private static boolean continueSurface(Entity entity, GravityState state) {
        PaintSurface previous = state.surface();
        AABB box = entity.getBoundingBox();
        double gap = previous.gap(box);
        double keep = keepDistance(entity);
        if (gap < -GravityPaintTuning.CONTACT_EPS || gap > keep) return false;
        AABB projected = box.move(previous.normal().scale(-gap)).inflate(1.01D);
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        PaintSurface best = null;
        double bestGap = Double.MAX_VALUE;
        for (int x = Mth.floor(projected.minX - 0.05D); x <= Mth.floor(projected.maxX + 0.05D); x++)
            for (int y = Mth.floor(projected.minY - 0.05D); y <= Mth.floor(projected.maxY + 0.05D); y++)
                for (int z = Mth.floor(projected.minZ - 0.05D); z <= Mth.floor(projected.maxZ + 0.05D); z++) {
                    cursor.set(x, y, z);
                    PaintSurface next = new PaintSurface(cursor, previous.face());
                    double planeChange = Math.abs(next.plane() - previous.plane());
                    double nextGap = next.gap(box);
                    if (next.pos().equals(previous.pos())
                            || (planeChange > 1.0E-6D && (planeChange > 1.0D
                                || !adjacentStep(previous, next)
                                || !GravityPaintRules.isPainted(entity.level(), previous.pos(), previous.face())))
                            || nextGap < -GravityPaintTuning.CONTACT_EPS || nextGap > keep
                            || !next.overlaps(box, GravityPaintTuning.SWITCH_MARGIN)
                            || !GravityPaintRules.isPainted(entity.level(), cursor, previous.face())) continue;
                    if (nextGap < bestGap) {
                        best = PaintSurface.of(cursor, previous.face());
                        bestGap = nextGap;
                    }
                }
        if (best == null) return false;
        state.lock(best);
        return true;
    }

    /** A step is a neighbouring tread one block along the plane and one along its normal. */
    private static boolean adjacentStep(PaintSurface first, PaintSurface second) {
        int x = Math.abs(first.pos().getX() - second.pos().getX());
        int y = Math.abs(first.pos().getY() - second.pos().getY());
        int z = Math.abs(first.pos().getZ() - second.pos().getZ());
        return x <= 1 && y <= 1 && z <= 1 && x + y + z == 2;
    }

    /** Only painted, connected treads can increase vanilla's step height to one block. */
    public static double paintedStepHeight(Player player, Vec3 motion, double vanillaStep) {
        return vanillaStep > 0 && hasPaintedUpStep(player, motion) ? Math.max(vanillaStep, 1.001D) : vanillaStep;
    }

    /** Shared by the walking step attempt and validation of its combined movement packet. */
    public static boolean hasPaintedUpStep(Player player, Vec3 motion) {
        GravityState state = peek(player);
        if (state == null || !state.locked() || player.getAbilities().flying
                || player.isFallFlying() || !GravityPaintRules.isPainted(player.level(), state.surface().pos(), state.surface().face()))
            return false;
        PaintSurface previous = state.surface();
        double gap = previous.gap(player.getBoundingBox());
        if (gap < -GravityPaintTuning.CONTACT_EPS || gap > GravityPaintTuning.CONTACT_EPS
                || motion.dot(previous.normal()) > GravityPaintTuning.SWITCH_PUSH) return false;
        AABB ahead = player.getBoundingBox().move(GravityDirectionUtil.project(motion, previous.normal()));
        for (Direction along : GravityDirectionUtil.ORDER) {
            if (along.getAxis() == previous.face().getAxis()) continue;
            BlockPos pos = previous.pos().relative(previous.face()).relative(along);
            PaintSurface next = PaintSurface.of(pos, previous.face());
            if (next.overlaps(ahead, GravityPaintTuning.SWITCH_MARGIN)
                    && GravityPaintRules.isPainted(player.level(), pos, previous.face()))
                return true;
        }
        return false;
    }

    /** Walk around a painted convex edge using the shared edge as the foot pivot. */
    private static boolean wrapCorner(Entity entity, GravityState state) {
        if (!(entity instanceof Player player) || player.getAbilities().flying || player.isFallFlying()) return false;
        PaintSurface previous = state.surface();
        if (!GravityPaintRules.isPainted(player.level(), previous.pos(), previous.face())) return false;
        double gap = previous.gap(player.getBoundingBox());
        if (gap < -GravityPaintTuning.CONTACT_EPS || gap > GravityPaintTuning.CONTACT_EPS
                || player.getDeltaMovement().dot(previous.normal()) > GravityPaintTuning.SWITCH_PUSH) return false;
        for (Direction face : GravityDirectionUtil.ORDER) {
            if (face.getAxis() == previous.face().getAxis()
                    || !GravityPaintRules.isPainted(player.level(), previous.pos(), face)) continue;
            PaintSurface next = PaintSurface.of(previous.pos(), face);
            double beyond = (player.position().get(face.getAxis()) - next.plane()) * face.getAxisDirection().getStep();
            if (beyond <= GravityPaintTuning.SWITCH_MARGIN
                    || beyond > player.getBbWidth() / 2.0D + GravityPaintTuning.KEEP_MARGIN) continue;
            Vec3 feet = player.position().with(face.getAxis(), next.plane() + .001D * face.getAxisDirection().getStep())
                    .with(previous.face().getAxis(), previous.plane() + .001D * previous.face().getAxisDirection().getStep());
            if (!next.overlaps(GravityPlayerGeometry.box(player, feet, next.gravity()), GravityPaintTuning.SWITCH_MARGIN)
                    || !GravityPlayerGeometry.fits(player, feet, next.gravity())) continue;
            Vec3 oldNormal = previous.normal(), newNormal = next.normal();
            Vec3 velocity = turnAroundEdge(player.getDeltaMovement(), oldNormal, newNormal);
            Vec3 forward = turnAroundEdge(GravityDirectionUtil.toWorld(GravityDirectionUtil.horizontalFacing(player.getYRot()), state.gravity()),
                    oldNormal, newNormal);
            Vec3 localForward = GravityDirectionUtil.toLocal(forward, next.gravity());
            float yaw = (float) Math.toDegrees(Math.atan2(-localForward.x, localForward.z));
            state.lock(next);
            player.setPos(feet.x, feet.y, feet.z);
            player.setDeltaMovement(velocity);
            player.setYRot(yaw);
            player.setYHeadRot(yaw);
            player.resetFallDistance();
            player.setOnGround(false);
            return true;
        }
        return false;
    }

    private static Vec3 turnAroundEdge(Vec3 vector, Vec3 oldNormal, Vec3 newNormal) {
        double alongOld = vector.dot(oldNormal), alongNew = vector.dot(newNormal);
        return vector.subtract(oldNormal.scale(alongOld)).subtract(newNormal.scale(alongNew))
                .add(newNormal.scale(alongOld)).subtract(oldNormal.scale(alongNew));
    }

    private static double keepDistance(Entity entity) {
        if (!(entity instanceof Player player)) return GravityPaintTuning.KEEP_DISTANCE;
        double acceleration = Math.max(0.01D, player.getAttributeValue(net.minecraftforge.common.ForgeMod.ENTITY_GRAVITY.get()));
        double jumpVelocity = player.getJumpPower();
        var boost = player.getEffect(net.minecraft.world.effect.MobEffects.JUMP);
        if (boost != null) jumpVelocity += (boost.getAmplifier() + 1) * 0.1D;
        double height = dev.xiaoye.doraemon.scale.ScaleAttributes.jumpHeight(jumpVelocity, acceleration)
                * dev.xiaoye.doraemon.scale.ScaleAttributes.jumpMultiplier(dev.xiaoye.doraemon.scale.ScaleAttributes.scale(player));
        return Math.max(GravityPaintTuning.PLAYER_KEEP_DISTANCE, height + 0.4D);
    }

    /** 当前锁定的表面是否还能当支撑面：油漆还在、仍然贴着、没有走出面范围。 */
    private static boolean stillSupported(Entity entity, GravityState state) {
        PaintSurface surface = state.surface();
        if (!GravityPaintRules.isPainted(entity.level(), surface.pos(), surface.face())) return false;
        AABB box = entity.getBoundingBox();
        double gap = surface.gap(box);
        double keepDistance = keepDistance(entity);
        if (gap < -GravityPaintTuning.CONTACT_EPS || gap > keepDistance) return false;
        return surface.overlaps(box, GravityPaintTuning.KEEP_MARGIN);
    }

    /**
     * 寻找可以吸附的新表面：必须在接触范围内、包围盒在该面的矩形上、并且实体正压向它
     * （本 tick 被它挡住、或速度朝它、或本来就是同一方向，用于重新吸附）。
     */
    private static boolean switchTo(Entity entity, GravityState state, boolean cornerOnly) {
        Level level = entity.level();
        AABB box = entity.getBoundingBox();
        int minX = Mth.floor(box.minX - SEARCH_RANGE);
        int minY = Mth.floor(box.minY - SEARCH_RANGE);
        int minZ = Mth.floor(box.minZ - SEARCH_RANGE);
        int maxX = Mth.floor(box.maxX + SEARCH_RANGE);
        int maxY = Mth.floor(box.maxY + SEARCH_RANGE);
        int maxZ = Mth.floor(box.maxZ + SEARCH_RANGE);
        // No negative-result cache: painting/erasing and chunk updates take effect in this very tick.
        // Keep the release path in update() intact when the last supporting face disappears.
        if (!GravityPaintRules.hasPaintInArea(level, minX, minZ, maxX, maxZ)) return false;
        Vec3 velocity = entity.getDeltaMovement();
        Vec3 currentDown = state.down();
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        Direction bestFace = null;
        int bestX = 0;
        int bestY = 0;
        int bestZ = 0;
        double bestGap = Double.MAX_VALUE;
        double bestAlign = -2.0D;
        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    cursor.set(x, y, z);
                    int mask = GravityPaintRules.maskAt(level, cursor);
                    if (mask == 0) continue;
                    for (Direction face : GravityDirectionUtil.ORDER) {
                        if ((mask & GravityPaintData.bit(face)) == 0) continue;
                        PaintSurface surface = new PaintSurface(cursor, face);
                        double gap = surface.gap(box);
                        boolean vanillaWallContact = !state.tilted() && entity instanceof Player player && player.horizontalCollision
                                && face.getAxis() != Direction.Axis.Y && gap <= GravityPaintTuning.CONTACT_EPS;
                        // Remote player movement sends positions, not input velocity. Both the
                        // inward velocity and collision flags can already be clipped on the server.
                        boolean touching = (entity instanceof Player || entity instanceof ItemEntity)
                                && gap >= -GravityPaintTuning.CONTACT_EPS && gap <= GravityPaintTuning.CONTACT_EPS;
                        if (cornerOnly && (surface.gravity() == state.gravity()
                                || (!state.blockedAgainst(face) && !vanillaWallContact && !touching))) continue;
                        if (gap < -GravityPaintTuning.CONTACT_EPS || gap > GravityPaintTuning.SWITCH_EPS) continue;
                        if (!surface.overlaps(box, GravityPaintTuning.SWITCH_MARGIN)) continue;
                        if (!pressing(state, surface, velocity) && !vanillaWallContact && !touching) continue;
                        if (entity instanceof Player player && state.gravity() != surface.gravity()) {
                            Vec3 feet = GravityPlayerGeometry.feetOnSurface(player, surface);
                            if (!surface.overlaps(GravityPlayerGeometry.box(player, feet, surface.gravity()), GravityPaintTuning.SWITCH_MARGIN)
                                    || !GravityPlayerGeometry.fits(player, feet, surface.gravity())) continue;
                        }
                        // 更贴近的表面优先；一样贴近时，方向和当前重力更一致的面优先（墙角防抖）。
                        double align = Vec3.atLowerCornerOf(surface.gravity().getNormal()).dot(currentDown);
                        if (bestFace != null && !(gap < bestGap - 1.0E-6D || (gap < bestGap + 1.0E-6D && align > bestAlign))) continue;
                        bestFace = face;
                        bestX = x;
                        bestY = y;
                        bestZ = z;
                        bestGap = gap;
                        bestAlign = align;
                    }
                }
            }
        }
        if (bestFace == null) return false;
        PaintSurface target = PaintSurface.of(new BlockPos(bestX, bestY, bestZ), bestFace);
        return attach(entity, state, target);
    }

    private static boolean attach(Entity entity, GravityState state, PaintSurface target) {
        if (entity instanceof Player player && state.gravity() != target.gravity()) {
            Vec3 feet = GravityPlayerGeometry.feetOnSurface(player, target);
            if (!GravityPlayerGeometry.fits(player, feet, target.gravity())) return false;
            state.lock(target);
            player.setPos(feet.x, feet.y, feet.z);
            player.resetFallDistance();
            player.setOnGround(false);
        } else {
            state.lock(target);
        }
        return true;
    }

    private static void release(Entity entity, GravityState state) {
        if (entity instanceof Player player && state.tilted()) {
            Vec3 feet = GravityPlayerGeometry.safeOrdinaryFeet(player);
            // Keep the existing safe body until there is room to stand; never embed it.
            if (feet == null) return;
            state.unlock();
            player.setPos(feet.x, feet.y, feet.z);
            player.resetFallDistance();
            player.setOnGround(false);
        } else {
            state.unlock();
        }
    }

    private static boolean pressing(GravityState state, PaintSurface surface, Vec3 velocity) {
        Vec3 normal = surface.normal();
        if (velocity.dot(normal) < -GravityPaintTuning.SWITCH_PUSH) return true;
        if (state.blockedAgainst(surface.face())) return true;
        return state.locked() && state.gravity() == surface.gravity();
    }

    /** 扔出物品时继承玩家当前的主观地面，物品随后独立检测和保存自己的状态。 */
    public static void inheritToss(Player player, ItemEntity item) {
        GravityState playerState = peek(player);
        if (playerState == null || !playerState.locked()) return;
        PaintSurface surface = playerState.surface();
        if (!GravityPaintRules.isPainted(item.level(), surface.pos(), surface.face())) return;
        GravityState itemState = state(item);
        itemState.lock(surface);
        saveEntityState(item, itemState);
    }

    private GravityManager() {}
}
