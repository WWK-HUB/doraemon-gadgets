package dev.xiaoye.doraemon.momotaro;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import java.util.EnumSet;

/**
 * 骑乘时占据移动/跳跃/视线目标，压制自主 AI。骑手输入在 Mob.serverAiStep
 * 的原生控制器运行后写入，避免被不同生物的 MoveControl 覆盖。
 */
public final class MomotaroRideControlGoal extends Goal {
    private final Mob mob;

    public MomotaroRideControlGoal(Mob mob) {
        this.mob = mob;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.JUMP, Goal.Flag.LOOK));
    }

    @Override public boolean canUse() {
        return !MomotaroMount.usesNativeRiding(mob) && MomotaroMount.serverRider(mob) != null;
    }

    @Override public boolean canContinueToUse() {
        return canUse() && mob.isAlive();
    }

    @Override public void start() {
        mob.getNavigation().stop();
    }

    @Override public void stop() {
        mob.getNavigation().stop();
        mob.setXxa(0);
        mob.setYya(0);
        mob.setZza(0);
        mob.setJumping(false);
    }
}
