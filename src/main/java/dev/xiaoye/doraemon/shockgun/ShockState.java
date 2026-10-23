package dev.xiaoye.doraemon.shockgun;

import dev.xiaoye.doraemon.mixin.ShockCreeperAccessor;
import dev.xiaoye.doraemon.registry.GadgetRegistry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.player.Player;

/**
 * 休克状态的统一入口。
 *
 * <p>效果本身是普通 MobEffect，因此死亡、卸载、存档、重载、跨维度都由原版机制处理；
 * 苏醒免疫时间存在实体持久化数据里，不会随实体卸载丢失。</p>
 */
public final class ShockState {
    private static final String IMMUNE_UNTIL = "doraemon_gadgets_shock_immune_until";

    public static boolean isShocked(LivingEntity entity) {
        return entity != null && entity.hasEffect(GadgetRegistry.SHOCK.get());
    }

    /**
     * 施加休克。已经休克或处于免疫期时不刷新、不叠加、不改状态。
     *
     * @return 是否真正进入了休克状态
     */
    public static boolean apply(LivingEntity target, int duration) {
        if (target == null || target.level().isClientSide || !target.isAlive() || target.isRemoved()) {
            return false;
        }
        if (isShocked(target) || isImmune(target) || ShockTags.isImmune(target.getType())
                || (!(target instanceof Mob) && !(target instanceof Player) && !ShockTags.isAllowed(target.getType()))) {
            return false;
        }
        MobEffectInstance instance = new MobEffectInstance(GadgetRegistry.SHOCK.get(), duration, 0, false, true, true);
        if (!target.canBeAffected(instance) || !target.addEffect(instance)) {
            return false;
        }
        stopActions(target);
        if (target instanceof Creeper creeper) {
            creeper.setSwellDir(-1);
            ((ShockCreeperAccessor) creeper).doraemon$setSwell(0);
        }
        return true;
    }

    /** Clear voluntary input, not velocity: falling, currents and external knockback still work. */
    public static void stopActions(LivingEntity entity) {
        entity.xxa = 0;
        entity.yya = 0;
        entity.zza = 0;
        entity.setSpeed(0);
        entity.setJumping(false);
        entity.setSprinting(false);
        if (entity.isUsingItem()) entity.stopUsingItem();
        if (entity instanceof Mob mob) {
            if (mob.getTarget() != null) mob.setTarget(null);
            mob.getNavigation().stop();
        }
    }

    public static boolean isImmune(LivingEntity entity) {
        CompoundTag data = entity.getPersistentData();
        return data.contains(IMMUNE_UNTIL) && entity.level().getGameTime() < data.getLong(IMMUNE_UNTIL);
    }

    /** 记录苏醒后的免疫窗口。 */
    public static void markImmunity(LivingEntity entity) {
        if (entity.level().isClientSide) {
            return;
        }
        int immunity = entity instanceof Player ? ShockGunTuning.PLAYER_IMMUNITY_TICKS : ShockGunTuning.MOB_IMMUNITY_TICKS;
        entity.getPersistentData().putLong(IMMUNE_UNTIL, entity.level().getGameTime() + immunity);
    }

    public static int immunityTicks(LivingEntity entity) {
        return entity instanceof Player ? ShockGunTuning.PLAYER_IMMUNITY_TICKS : ShockGunTuning.MOB_IMMUNITY_TICKS;
    }

    private ShockState() {
    }
}
