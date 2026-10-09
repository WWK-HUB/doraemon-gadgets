package dev.xiaoye.doraemon.adaptationlight;

import dev.xiaoye.doraemon.DoraemonGadgets;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingBreatheEvent;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 环境适应的实际效果。所有判定都只读同一个环境适应 Buff，所以图标消失时效果一定同时消失。
 */
@Mod.EventBusSubscriber(modid = DoraemonGadgets.MOD_ID)
public final class AdaptationEvents {
    /** 溺水：适应期间不消耗氧气，氧气始终是满的，不会走到溺水伤害。 */
    @SubscribeEvent public static void breathe(LivingBreatheEvent event) {
        if (!EnvironmentalAdaptation.isAdapted(event.getEntity())) return;
        event.setCanBreathe(true);
        event.setCanRefillAir(true);
    }

    /**
     * 环境伤害免疫只认「环境来源」：溺水、冻结、直接火焰、着火、岩浆、岩浆方块。
     * 火球、爆炸、怪物攻击这些战斗伤害不在其中，所以适应灯不会把攻击也一起免疫。
     */
    @SubscribeEvent public static void attack(LivingAttackEvent event) {
        if (!EnvironmentalAdaptation.isAdapted(event.getEntity())) return;
        if (isEnvironmentDamage(event.getSource())) event.setCanceled(true);
    }

    private static boolean isEnvironmentDamage(DamageSource source) {
        return source.is(dev.xiaoye.doraemon.compat.CompatTags.ENVIRONMENT_DAMAGE)
                || source.is(DamageTypes.DROWN) || source.is(DamageTypes.FREEZE)
                || source.is(DamageTypes.IN_FIRE) || source.is(DamageTypes.ON_FIRE)
                || source.is(DamageTypes.LAVA) || source.is(DamageTypes.HOT_FLOOR);
    }

    /** Buff 自然到期：客户端视觉本来就会跟着失效，这里只补提示和消散粒子。 */
    @SubscribeEvent public static void expired(MobEffectEvent.Expired event) {
        if (event.getEffectInstance() == null
                || event.getEffectInstance().getEffect() != EnvironmentalAdaptation.effect()) return;
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide() || !(entity.level() instanceof ServerLevel level)) return;
        if (entity instanceof Player player) {
            player.displayClientMessage(Component.translatable("message.doraemon_gadgets.environmental_adaptation.ended"), true);
        }
        dissipate(level, entity);
    }

    private static void dissipate(ServerLevel level, LivingEntity entity) {
        AABB box = entity.getBoundingBox();
        double x = entity.getX();
        double y = box.minY + box.getYsize() * 0.5D;
        double z = entity.getZ();
        double spread = Math.max(box.getXsize(), box.getZsize()) * 0.5D;
        int half = AdaptationTuning.END_PARTICLE_COUNT / 2;
        level.sendParticles(ParticleTypes.END_ROD, x, y, z, half, spread, box.getYsize() * 0.5D, spread, 0.02D);
        level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, x, y, z, half, spread, box.getYsize() * 0.5D, spread, 0.02D);
    }

    private AdaptationEvents() {}
}
