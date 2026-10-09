package dev.xiaoye.doraemon.momotaro;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import java.util.EnumSet;

/**
 * 桃太郎伙伴的「呆在原地」目标：被切换为停留后占据移动/跳跃 AI，
 * 压制游荡等自主移动；骑乘、动画与战斗判断不受影响。
 */
public final class MomotaroStayGoal extends Goal {
    private final Mob mob;

    public MomotaroStayGoal(Mob mob) {
        this.mob = mob;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.JUMP));
    }

    @Override public boolean canUse() {
        return MomotaroState.isStaying(mob);
    }

    @Override public boolean canContinueToUse() {
        return MomotaroState.isStaying(mob);
    }

    @Override public void start() {
        mob.getNavigation().stop();
    }

    @Override public void tick() {
        // 停留即什么都不做，只靠目标占用压制其他移动 AI
    }
}
