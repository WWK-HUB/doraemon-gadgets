package dev.xiaoye.doraemon.momotaro;

import dev.xiaoye.doraemon.registry.GadgetRegistry;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

/** 投掷出去的桃太郎饭团：命中生物视为它吃下饭团，命中方块就地消失（耐久已在掷出时结算）。 */
public final class MomotaroDumplingProjectile extends ThrowableItemProjectile {
    public MomotaroDumplingProjectile(EntityType<? extends MomotaroDumplingProjectile> type, Level level) {
        super(type, level);
    }

    public MomotaroDumplingProjectile(Level level, Player thrower) {
        super(GadgetRegistry.MOMOTARO_PROJECTILE.get(), thrower, level);
    }

    @Override protected Item getDefaultItem() {
        return GadgetRegistry.MOMOTARO_DUMPLING.get();
    }

    /** 穿过玩家、盔甲架等无效目标，也穿过主人正骑乘的坐骑，避免白白浪费耐久。 */
    @Override public boolean canHitEntity(Entity target) {
        if (getOwner() instanceof Player player && target == player.getRootVehicle()) return false;
        return MomotaroRules.canBeAffected(target) && super.canHitEntity(target);
    }

    @Override protected void onHitEntity(EntityHitResult result) {
        super.onHitEntity(result);
        if (level().isClientSide || !(result.getEntity() instanceof LivingEntity living)) return;
        if (getOwner() instanceof Player player && level() instanceof ServerLevel server) {
            MomotaroInteractions.apply(server, player, living);
        }
    }

    @Override protected void onHit(HitResult result) {
        super.onHit(result);
        if (level().isClientSide) return;
        level().broadcastEntityEvent(this, (byte) 3);
        level().playSound(null, getX(), getY(), getZ(), SoundEvents.GENERIC_EAT, SoundSource.NEUTRAL, 0.6F, 1.2F);
        discard();
    }

    /** 命中消散的粒子（客户端广播事件 3）。 */
    @Override public void handleEntityEvent(byte id) {
        if (id == 3) {
            for (int i = 0; i < 6; i++) {
                level().addParticle(ParticleTypes.COMPOSTER,
                        getX() + (this.random.nextDouble() - 0.5D) * 0.3D,
                        getY() + this.random.nextDouble() * 0.3D,
                        getZ() + (this.random.nextDouble() - 0.5D) * 0.3D, 0, 0, 0);
            }
        }
        super.handleEntityEvent(id);
    }

    /** 投掷物自身携带渲染用物品（微黄色饭团球）。 */
    @Override public ItemStack getItem() {
        ItemStack item = super.getItem();
        return item.isEmpty() ? new ItemStack(getDefaultItem()) : item;
    }
}
