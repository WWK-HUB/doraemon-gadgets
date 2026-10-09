package dev.xiaoye.doraemon.momotaro;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.AvoidEntityGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RangedAttackGoal;
import net.minecraft.world.entity.ai.goal.RangedBowAttackGoal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;

/**
 * 桃太郎伙伴 AI 的统一挂载点。优先级设计：
 * 骑乘控制优先于原版优先级 0 的浮水目标，避免马的挣脱、恐慌等目标夺取控制；
 * 跟随 1 与骑乘互斥（骑乘时不跟随、不骑乘时不控制），
 * 两者都必须压过生物自身的移动目标（鱼类游动、恶魂随机飞行等多在 2~8 级），
 * 否则部分生物驯服后不会跟随；停留 2 在未跟随/未骑乘时压制游荡。
 * 挂载时同时按该生物自己的 Goal 计算骑乘速度倍率（取逃跑/攻击等较大速度）。
 */
public final class MomotaroAi {
    private static final int RIDE_CONTROL_PRIORITY = -1;
    private static final int FOLLOW_PRIORITY = 1;
    private static final int STAY_PRIORITY = 2;

    /** 驯服成功与实体重新加载（含跨维度）时调用；幂等，不会重复添加。 */
    public static void attachGoals(Mob mob) {
        boolean hasRide = hasGoal(mob, MomotaroRideControlGoal.class);
        boolean hasStay = hasGoal(mob, MomotaroStayGoal.class);
        boolean hasFollow = hasGoal(mob, MomotaroFollowGoal.class);
        if (!hasRide) mob.goalSelector.addGoal(RIDE_CONTROL_PRIORITY, new MomotaroRideControlGoal(mob));
        if (!hasStay) mob.goalSelector.addGoal(STAY_PRIORITY, new MomotaroStayGoal(mob));
        if (!hasFollow) mob.goalSelector.addGoal(FOLLOW_PRIORITY, new MomotaroFollowGoal(mob));
        MomotaroState.setRideSpeedMultiplier(mob, rideSpeedMultiplier(mob));
    }

    /** 最大速度倍率 = 生物自己的 Goal 中最大的 speedModifier（逃跑 > 攻击 > 1.0 行走）。 */
    private static double rideSpeedMultiplier(Mob mob) {
        double best = 1.0D;
        for (WrappedGoal wrapped : mob.goalSelector.getAvailableGoals()) {
            Goal goal = wrapped.getGoal();
            if (goal instanceof PanicGoal panic) best = Math.max(best, panic.speedModifier);
            else if (goal instanceof AvoidEntityGoal<?> avoid) best = Math.max(best, avoid.sprintSpeedModifier);
            else if (goal instanceof MeleeAttackGoal melee) best = Math.max(best, melee.speedModifier);
            else if (goal instanceof RangedBowAttackGoal ranged) best = Math.max(best, ranged.speedModifier);
            else if (goal instanceof RangedAttackGoal ranged2) best = Math.max(best, ranged2.speedModifier);
        }
        return best;
    }

    private static boolean hasGoal(Mob mob, Class<? extends Goal> type) {
        for (WrappedGoal wrapped : mob.goalSelector.getAvailableGoals()) {
            if (type.isInstance(wrapped.getGoal())) return true;
        }
        return false;
    }

    private MomotaroAi() {}
}
