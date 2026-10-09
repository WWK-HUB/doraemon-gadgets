package dev.xiaoye.doraemon.momotaro;

import dev.xiaoye.doraemon.orchestra.OrchestraEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;

/**
 * 「哪些生物可以吃桃太郎饭团」的统一判断。
 * 原则上所有正常 LivingEntity（含第三方 Mod 生物）都可以，只排除少数明确不合适的类型；
 * 以后发现异常实体时把类型加进 {@link MomotaroTuning#UNAFFECTABLE} 即可。
 */
public final class MomotaroRules {
    public static boolean canBeAffected(Entity entity) {
        if (!(entity instanceof LivingEntity living)) return false;
        if (!living.isAlive() || living.isRemoved()) return false;
        if (living instanceof Player || living instanceof ArmorStand || living instanceof OrchestraEntity) return false;
        return !living.isMultipartEntity() && !MomotaroTuning.UNAFFECTABLE.contains(living.getType())
                && dev.xiaoye.doraemon.compat.CompatRules.entityAllowed(living.getType(),
                dev.xiaoye.doraemon.compat.CompatTags.BIND_ALLOWED, dev.xiaoye.doraemon.compat.CompatTags.BIND_DENIED);
    }

    public enum Support { UNSUPPORTED, BINDING, RIDING }
    public static Support support(Entity entity) {
        if (!canBeAffected(entity)) return Support.UNSUPPORTED;
        if (!(entity instanceof net.minecraft.world.entity.Mob mob)
                || mob.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED) == null
                || !dev.xiaoye.doraemon.compat.CompatRules.entityAllowed(mob.getType(),
                dev.xiaoye.doraemon.compat.CompatTags.RIDE_ALLOWED, dev.xiaoye.doraemon.compat.CompatTags.RIDE_DENIED))
            return Support.BINDING;
        return Support.RIDING;
    }

    private MomotaroRules() {}
}
