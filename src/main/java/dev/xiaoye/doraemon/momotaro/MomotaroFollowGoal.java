package dev.xiaoye.doraemon.momotaro;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.Squid;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;
import java.util.EnumSet;
import java.util.UUID;

/** Native navigation to a collision-sized ring, never a teleport or riding-speed multiplier. */
public final class MomotaroFollowGoal extends Goal {
    public static final double MAX_SPEED = 0.36D;
    private static final int PATH_INTERVAL = 10;
    private final Mob mob;
    private Player owner;
    private int scanCooldown;
    private int pathRecalc;
    private int failures;
    private Vec3 lastOwner;
    private float lastWidth;
    private float lastOwnerWidth;
    private Vec3 nativeTarget;
    private Vec3 progressPosition;
    private int progressTicks;
    private boolean settled;

    public MomotaroFollowGoal(Mob mob) {
        this.mob = mob;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    public static double stopDistance(Mob mob, Player owner) {
        double bodies = (mob.getBbWidth() + owner.getBbWidth()) / Math.sqrt(2.0D);
        return Math.max(3.5D, bodies + 2.5D);
    }

    public static double startDistance(Mob mob, Player owner) {
        return stopDistance(mob, owner) + 2.5D;
    }

    public static double speedModifier(Mob mob, Player owner) {
        double attribute = mob.getAttributeValue(Attributes.MOVEMENT_SPEED);
        double target = owner.isSprinting() ? MAX_SPEED : 0.32D;
        return Math.min(owner.isSprinting() ? 2.0D : 1.8D, target / Math.max(0.001D, attribute));
    }

    private boolean eligible() {
        return MomotaroState.isFollowing(mob) && MomotaroMount.serverRider(mob) == null
                && !mob.isPassenger() && !mob.isVehicle() && !mob.isLeashed() && mob.getTarget() == null
                && !(mob instanceof net.minecraft.world.entity.animal.Animal animal && animal.isInLove())
                && owner != null && owner.isAlive() && !owner.isSpectator() && owner.level() == mob.level()
                && !(owner instanceof net.minecraft.server.level.ServerPlayer server && server.hasDisconnected());
    }

    @Override public boolean canUse() {
        if (--scanCooldown <= 0) {
            scanCooldown = 10;
            UUID id = MomotaroState.ownerUuid(mob);
            owner = id == null || !(mob.level() instanceof ServerLevel level) ? null
                    : level.getServer().getPlayerList().getPlayer(id);
        }
        boolean changed = owner != null && (lastOwner == null || lastOwner.distanceToSqr(owner.position()) > 4
                || Math.abs(lastWidth - mob.getBbWidth()) > 0.05F || Math.abs(lastOwnerWidth - owner.getBbWidth()) > 0.05F);
        return eligible() && (failures < 4 || changed) && (mob.distanceTo(owner) >= startDistance(mob, owner)
                || mob.getBoundingBox().inflate(0.25D).intersects(owner.getBoundingBox()));
    }

    @Override public boolean canContinueToUse() {
        return eligible() && failures < 4;
    }

    @Override public void start() {
        pathRecalc = 0;
        failures = 0;
        lastOwner = null;
        progressPosition = mob.position();
        progressTicks = 0;
        settled = false;
    }

    @Override public boolean requiresUpdateEveryTick() { return true; }

    @Override public void stop() {
        nativeTarget = null;
        clearMovement(mob);
    }

    public static void clearMovement(Mob mob) {
        mob.getNavigation().stop();
        mob.getMoveControl().setWantedPosition(mob.getX(), mob.getY(), mob.getZ(), 0);
        mob.setSpeed(0);
        mob.setXxa(0);
        mob.setZza(0);
        mob.setYya(0);
        if (mob instanceof Squid squid) squid.setMovementVector(0, 0, 0);
    }

    public static void modeChanged(Mob mob) {
        clearMovement(mob);
        for (var wrapped : mob.goalSelector.getAvailableGoals()) if (wrapped.getGoal() instanceof MomotaroFollowGoal follow) {
            follow.failures = 0;
            follow.settled = false;
            follow.lastOwner = null;
            follow.nativeTarget = null;
            follow.pathRecalc = 0;
        }
    }

    @Override public void tick() {
        if (!eligible()) { stop(); return; }
        mob.getLookControl().setLookAt(owner, 30, 30);
        boolean resized = Math.abs(lastWidth - mob.getBbWidth()) > 0.05F
                || Math.abs(lastOwnerWidth - owner.getBbWidth()) > 0.05F;
        boolean moved = lastOwner == null || lastOwner.distanceToSqr(owner.position()) > 4;
        double distance = mob.distanceTo(owner), stopDistance = stopDistance(mob, owner);
        boolean needsRoom = mob.getBoundingBox().inflate(0.25D).intersects(owner.getBoundingBox())
                || resized && distance < stopDistance - 0.75D;
        if (resized) settled = false;
        if (!needsRoom && ((settled && distance < startDistance(mob, owner)) || distance <= stopDistance
                || mob.getNavigation().isDone() && lastOwner != null && distance <= stopDistance + 0.75D)) {
            settled = true;
            stop();
            return;
        }
        settled = false;
        if (resized || moved) {
            clearMovement(mob);
            pathRecalc = 0;
            failures = 0;
            nativeTarget = null;
            lastWidth = mob.getBbWidth();
            lastOwnerWidth = owner.getBbWidth();
            lastOwner = owner.position();
        }
        if (++progressTicks >= 60) {
            if (mob.position().distanceToSqr(progressPosition) < 0.16D) {
                clearMovement(mob);
                nativeTarget = null;
                pathRecalc = 80;
                failures = 4;
            }
            progressPosition = mob.position();
            progressTicks = 0;
        }
        if (--pathRecalc > 0) return;
        nativeTarget = null;
        boolean aquatic = mob instanceof WaterAnimal || mob instanceof net.minecraft.world.entity.monster.Guardian;
        boolean flying = MomotaroMount.canFly(mob);
        if (aquatic && !mob.isInWaterOrBubble()) { pathRecalc = 80; return; }
        Vec3 away = mob.position().subtract(owner.position());
        Vec3 horizontal = new Vec3(away.x, 0, away.z);
        if (horizontal.lengthSqr() < 0.001D) horizontal = new Vec3(1, 0, 0);
        horizontal = horizontal.normalize().scale(stopDistance(mob, owner) + 0.25D);
        for (double angle : new double[]{0, 0.9, -0.9}) {
            double x = horizontal.x * Math.cos(angle) - horizontal.z * Math.sin(angle);
            double z = horizontal.x * Math.sin(angle) + horizontal.z * Math.cos(angle);
            double y = flying ? owner.getY() + owner.getBbHeight() * 0.5D : owner.getY();
            Vec3 target = new Vec3(owner.getX() + x, y, owner.getZ() + z);
            for (int offset : new int[]{0, 1, -1, 2, -2}) {
                Vec3 candidate = target.add(0, offset, 0);
                BlockPos block = BlockPos.containing(candidate);
                if (aquatic && !mob.level().getFluidState(block).is(net.minecraft.tags.FluidTags.WATER)) continue;
                if (!aquatic && !flying && mob.level().getBlockState(block.below()).getCollisionShape(mob.level(), block.below()).isEmpty()) continue;
                if (!mob.level().noCollision(mob, mob.getBoundingBox().move(candidate.subtract(mob.position())))) continue;
                if (flying && (!(mob.getNavigation() instanceof net.minecraft.world.entity.ai.navigation.FlyingPathNavigation)
                        || mob instanceof net.minecraft.world.entity.monster.Phantom || mob instanceof net.minecraft.world.entity.ambient.Bat)) {
                    if (!mob.level().noCollision(mob, mob.getBoundingBox().expandTowards(candidate.subtract(mob.position())))) continue;
                    nativeTarget = candidate;
                    mob.getMoveControl().setWantedPosition(candidate.x, candidate.y, candidate.z, speedModifier(mob, owner));
                    failures = 0;
                    pathRecalc = PATH_INTERVAL;
                    return;
                }
                // Path.getEntityPosAtNode adds this width-dependent center offset.
                // Feed a node anchor, not an unadjusted large-body center.
                double centerOffset = (int) (mob.getBbWidth() + 1.0F) * 0.5D;
                BlockPos anchor = BlockPos.containing(candidate.add(0.5D - centerOffset, 0, 0.5D - centerOffset));
                Path path = mob.getNavigation().createPath(anchor, 0);
                if (path != null && path.canReach() && mob.getNavigation().moveTo(path, speedModifier(mob, owner))) {
                    failures = 0;
                    pathRecalc = PATH_INTERVAL;
                    if (mob instanceof Slime) nativeTarget = candidate;
                    return;
                }
                // Some native flyers and squid have no usable PathNavigation. A clear
                // full-body corridor is required before using their existing controller.
                if ((flying || mob instanceof Squid && mob.isInWaterOrBubble())
                        && mob.level().noCollision(mob, mob.getBoundingBox().expandTowards(candidate.subtract(mob.position())))) {
                    nativeTarget = candidate;
                    mob.getMoveControl().setWantedPosition(candidate.x, candidate.y, candidate.z, speedModifier(mob, owner));
                    failures = 0;
                    pathRecalc = PATH_INTERVAL;
                    return;
                }
                if (flying || aquatic) break;
            }
        }
        clearMovement(mob);
        failures = Math.min(4, failures + 1);
        pathRecalc = 20 * failures;
    }

    /** Only this running goal may adapt special controls; wild/free/ridden mobs are untouched. */
    public static boolean controlsMovement(Mob mob) {
        if (!MomotaroState.isTamed(mob)) return false;
        return mob.goalSelector.getAvailableGoals().stream().anyMatch(wrapped -> wrapped.isRunning()
                && wrapped.getGoal() instanceof MomotaroFollowGoal follow && follow.eligible());
    }

    public static void afterControls(Mob mob, Vec3 beforeFlightAi) {
        if (!MomotaroState.isTamed(mob)) return;
        for (var wrapped : mob.goalSelector.getAvailableGoals()) {
            if (!wrapped.isRunning() || !(wrapped.getGoal() instanceof MomotaroFollowGoal follow) || !follow.eligible()) continue;
            double lift = !mob.isNoGravity() && !(mob instanceof net.minecraft.world.entity.FlyingMob)
                    ? mob.getAttributeValue(net.minecraftforge.common.ForgeMod.ENTITY_GRAVITY.get()) : 0;
            if (follow.settled && MomotaroMount.canFly(mob)) {
                Vec3 previous = beforeFlightAi == null ? mob.getDeltaMovement() : beforeFlightAi;
                mob.setDeltaMovement(previous.scale(0.8D).add(0, lift, 0));
            }
            if (follow.nativeTarget != null) {
                Vec3 direction = follow.nativeTarget.subtract(mob.position()).normalize();
                if (mob instanceof Squid squid && mob.isInWaterOrBubble()) {
                    Vec3 swim = direction.scale(Math.min(0.18D, mob.getAttributeValue(Attributes.MOVEMENT_SPEED)));
                    squid.setMovementVector((float) swim.x, (float) swim.y, (float) swim.z);
                    squid.setDeltaMovement(squid.getDeltaMovement().lerp(swim, 0.25D));
                } else if (MomotaroMount.canFly(mob)) {
                    // Bat/phantom controllers ignore MoveControl wanted positions. Steer
                    // gently only along the already collision-checked airborne corridor.
                    double pace = Math.min(0.25D, mob.getAttributeValue(Attributes.MOVEMENT_SPEED) * speedModifier(mob, follow.owner));
                    Vec3 previous = beforeFlightAi == null ? mob.getDeltaMovement() : beforeFlightAi;
                    mob.setDeltaMovement(previous.lerp(direction.scale(pace), 0.2D).add(0, lift, 0));
                } else if (mob instanceof Slime slime) {
                    slime.setYRot((float) Math.toDegrees(Math.atan2(-direction.x, direction.z)));
                    slime.setSpeed((float) Math.min(MAX_SPEED, slime.getAttributeValue(Attributes.MOVEMENT_SPEED) * speedModifier(slime, follow.owner)));
                    slime.setZza(1);
                    if (slime.onGround()) slime.getJumpControl().jump();
                }
            }
            Vec3 motion = mob.getDeltaMovement();
            double horizontal = motion.horizontalDistance();
            if (horizontal > MAX_SPEED) mob.setDeltaMovement(motion.x * MAX_SPEED / horizontal, motion.y, motion.z * MAX_SPEED / horizontal);
            if (MomotaroMount.canFly(mob) && Math.abs(mob.getDeltaMovement().y) > MAX_SPEED)
                mob.setDeltaMovement(mob.getDeltaMovement().x, Math.copySign(MAX_SPEED, mob.getDeltaMovement().y), mob.getDeltaMovement().z);
            return;
        }
    }
}
