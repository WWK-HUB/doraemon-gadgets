package dev.xiaoye.doraemon.momotaro;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.player.Player;

/**
 * 喂食与投掷共用的驯服流程：判定目标归属、写入状态、给出粒子与提示。
 * 消耗由调用方决定（直接喂食：新驯服/他人宠物各耗 1 点耐久；投掷：掷出时已结算）。
 */
public final class MomotaroInteractions {
    public enum TameResult { NEW_TAME, ALREADY_MINE, OTHER_OWNER, DENIED }

    /** 完整驯服判定；调用前先用 {@link MomotaroRules#canBeAffected} 过滤无关目标。 */
    public static TameResult apply(ServerLevel level, Player player, LivingEntity target) {
        if (!MomotaroRules.canBeAffected(target) || target.level() != level
                || player instanceof net.minecraft.server.level.ServerPlayer server && !dev.xiaoye.doraemon.compat.CompatRules.mayAccess(
                server, level, target.blockPosition(), dev.xiaoye.doraemon.compat.CompatAccessEvent.Action.TAME)) return TameResult.DENIED;
        if (MomotaroState.isTamed(target)) {
            if (MomotaroState.isOwner(target, player)) {
                hearts(level, target);
                player.displayClientMessage(Component.translatable("message.doraemon_gadgets.momotaro.already"), true);
                return TameResult.ALREADY_MINE;
            }
            player.displayClientMessage(Component.translatable("message.doraemon_gadgets.momotaro.other_owner"), true);
            return TameResult.OTHER_OWNER;
        }
        // 原版已有主人（例如别人驯服的狼）的生物不换主人
        if (target instanceof OwnableEntity ownable && ownable.getOwnerUUID() != null
                && !player.getUUID().equals(ownable.getOwnerUUID())) {
            player.displayClientMessage(Component.translatable("message.doraemon_gadgets.momotaro.other_owner"), true);
            return TameResult.OTHER_OWNER;
        }
        MomotaroState.tame(target, player);
        eatFeedback(level, target);
        player.displayClientMessage(Component.translatable("message.doraemon_gadgets.momotaro.tamed"), true);
        // 村民伙伴的交互方式不同（保留交易），驯服成功时额外提示一次
        if (target instanceof net.minecraft.world.entity.npc.Villager
                || target instanceof net.minecraft.world.entity.npc.WanderingTrader) {
            player.displayClientMessage(Component.translatable("message.doraemon_gadgets.momotaro.villager_hint"), false);
        }
        return TameResult.NEW_TAME;
    }

    private static void eatFeedback(ServerLevel level, LivingEntity target) {
        double midY = target.getY() + target.getBbHeight() * 0.6D;
        double wobble = target.getBbWidth() * 0.5D;
        level.playSound(null, target.getX(), midY, target.getZ(),
                SoundEvents.GENERIC_EAT, SoundSource.NEUTRAL, 0.8F, 0.9F);
        level.sendParticles(ParticleTypes.COMPOSTER, target.getX(), midY, target.getZ(),
                MomotaroTuning.EAT_PARTICLES, wobble, target.getBbHeight() * 0.3D, wobble, 0.02D);
        hearts(level, target);
    }

    private static void hearts(ServerLevel level, LivingEntity target) {
        level.sendParticles(ParticleTypes.HEART, target.getX(), target.getY() + target.getBbHeight() * 0.8D, target.getZ(),
                MomotaroTuning.HEART_PARTICLES, target.getBbWidth() * 0.4D, target.getBbHeight() * 0.2D, target.getBbWidth() * 0.4D, 0.0D);
    }

    private MomotaroInteractions() {}
}
