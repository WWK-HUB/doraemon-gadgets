package dev.xiaoye.doraemon.momotaro;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import java.util.EnumSet;
import java.util.UUID;

/**
 * 桃太郎伙伴的跟随目标：默认驯服后即跟随主人，超出一定距离寻路靠近，
 * 距离过远时尝试传送到主人附近（与原版宠物一致）；停留模式或被骑乘时不生效。
 * 跟随寻路会比原版闲逛更快；不同生物仍保留自身速度属性的差异。
 */
public final class MomotaroFollowGoal extends Goal {
    /** 超过该距离开始跟随。 */
    private static final double START_DISTANCE = 5.0D;
    /** 靠近到该距离即停止寻路。 */
    private static final double STOP_DISTANCE = 2.0D;
    /** 超过该距离尝试传送到主人身边（原版宠物为 12 格）。 */
    private static final double TELEPORT_DISTANCE = 20.0D;
    private static final double MIN_FOLLOW_SPEED = 2.5D;
    private static final int PATH_RECALC_INTERVAL = 5;
    private static final int OWNER_SCAN_INTERVAL = 10;

    private final Mob mob;
    private Player owner;
    private int scanCooldown;
    private int pathRecalc;

    public MomotaroFollowGoal(Mob mob) {
        this.mob = mob;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE));
    }

    private Player findOwner() {
        if (!(mob.level() instanceof ServerLevel level)) return null;
        UUID owner = MomotaroState.ownerUuid(mob);
        return owner == null ? null : level.getServer().getPlayerList().getPlayer(owner);
    }

    private boolean canStartFollowing() {
        if (MomotaroState.isStaying(mob) || MomotaroMount.serverRider(mob) != null || mob.isPassenger()
                || mob.getTarget() != null || inLove()) return false;
        if (owner == null || !owner.isAlive() || owner.isSpectator() || owner.level() != mob.level()) return false;
        return mob.distanceToSqr(owner) > START_DISTANCE * START_DISTANCE;
    }

    /** 发情期暂停跟随：让驯服的牛羊猪能正常靠近同伴繁殖。 */
    private boolean inLove() {
        return mob instanceof net.minecraft.world.entity.animal.Animal animal && animal.isInLove();
    }

    @Override public boolean canUse() {
        if (scanCooldown-- > 0) return owner != null && canStartFollowing();
        scanCooldown = OWNER_SCAN_INTERVAL;
        owner = findOwner();
        return canStartFollowing();
    }

    @Override public boolean canContinueToUse() {
        return owner != null && owner.isAlive() && !owner.isSpectator() && owner.level() == mob.level()
                && !MomotaroState.isStaying(mob) && MomotaroMount.serverRider(mob) == null
                && !mob.isPassenger() && mob.getTarget() == null && !inLove()
                && mob.distanceToSqr(owner) > STOP_DISTANCE * STOP_DISTANCE;
    }

    @Override public void start() {
        this.pathRecalc = 0;
    }

    @Override public boolean requiresUpdateEveryTick() {
        return true;   // 每 tick 朝向主人平滑跟随
    }

    @Override public void stop() {
        mob.getNavigation().stop();
    }

    @Override public void tick() {
        mob.getLookControl().setLookAt(owner, 30.0F, 30.0F);
        if (mob.distanceToSqr(owner) > TELEPORT_DISTANCE * TELEPORT_DISTANCE) {
            tryTeleportToOwner();
            return;
        }
        if (--pathRecalc <= 0) {
            pathRecalc = PATH_RECALC_INTERVAL;
            // 寻路失败的生物（鱿鱼、史莱姆等自定义移动）退化为朝主人的原生移动驱动
            if (!mob.getNavigation().moveTo(owner, Math.max(MIN_FOLLOW_SPEED, MomotaroState.rideSpeedMultiplier(mob)))) {
                mob.getMoveControl().setWantedPosition(owner.getX(), owner.getY(), owner.getZ(), 1.0D);
            }
        }
    }

    /** 原版宠物式找平地传送：随机采样主人周围位置，randomTeleport 自带落点安全检查。 */
    private void tryTeleportToOwner() {
        if (mob.isLeashed()) return;
        for (int attempt = 0; attempt < 10; attempt++) {
            double x = owner.getX() + (mob.getRandom().nextDouble() * 6.0D - 3.0D);
            double y = owner.getY() + mob.getRandom().nextInt(3) - 1;
            double z = owner.getZ() + (mob.getRandom().nextDouble() * 6.0D - 3.0D);
            if (mob.randomTeleport(x, y, z, false)) return;
        }
    }
}
