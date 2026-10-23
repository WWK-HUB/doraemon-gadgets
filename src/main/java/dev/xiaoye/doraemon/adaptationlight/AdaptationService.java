package dev.xiaoye.doraemon.adaptationlight;

import dev.xiaoye.doraemon.network.AdaptationNetwork;
import dev.xiaoye.doraemon.registry.GadgetRegistry;
import dev.xiaoye.doraemon.scale.ScaleService;
import net.minecraft.network.chat.Component;
import dev.xiaoye.doraemon.sound.DelayedSounds;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;

/**
 * 适应灯的服务端：有没有照到、照到谁、适应多久，全部在这里判定。
 * 客户端只发一次「我用了适应灯」，并负责画光束和身体扫描。
 */
public final class AdaptationService {
    /** 统一规则：普通右键照准星命中的其他单位，Shift + 右键照自己。 */
    public static void fire(Player user) {
        if (!(user.level() instanceof ServerLevel level) || !user.isAlive() || user.isSpectator()) return;
        Item light = GadgetRegistry.ADAPTATION_LIGHT.get();
        if (!user.getMainHandItem().is(light) || user.getCooldowns().isOnCooldown(light)) return;
        if (user.isShiftKeyDown()) {
            adapt(user, user);
            return;
        }
        LivingEntity target = ScaleService.pick(user, AdaptationTuning.RANGE);
        if (target == null) {
            // 没有命中有效单位：只有一次轻微失败提示，不产生任何适应状态。
            sound(level, user.getX(), user.getEyeY(), user.getZ(), SoundEvents.DISPENSER_FAIL, 0.3F, 1.4F);
            return;
        }
        adapt(user, target);
    }

    /** 一次照射：目标获得或刷新环境适应，随之上光束、扫描和反馈。 */
    public static void adapt(Player user, LivingEntity target) {
        if (!(user.level() instanceof ServerLevel level) || target.level() != user.level()
                || !user.isAlive() || user.isSpectator()) return;
        Item light = GadgetRegistry.ADAPTATION_LIGHT.get();
        if (!user.getMainHandItem().is(light) || user.getCooldowns().isOnCooldown(light)) return;
        if (!target.isAlive() || target.isRemoved() || target.isSpectator()) {
            sound(level, user.getX(), user.getEyeY(), user.getZ(), SoundEvents.DISPENSER_FAIL, 0.3F, 1.0F);
            return;
        }
        EnvironmentalAdaptation.apply(target);
        user.getCooldowns().addCooldown(light, AdaptationTuning.COOLDOWN_TICKS);
        AdaptationNetwork.scan(user, target);
        playSounds(level, user, target);
        message(user, target);
        dev.xiaoye.doraemon.equipment.GadgetDurability.use(user.getMainHandItem(), user, 1,
                p -> p.broadcastBreakEvent(net.minecraft.world.InteractionHand.MAIN_HAND));
    }

    private static void message(Player user, LivingEntity target) {
        user.displayClientMessage(Component.translatable(target == user
                ? "message.doraemon_gadgets.adaptation_light.self"
                : "message.doraemon_gadgets.adaptation_light.target", target.getDisplayName()), true);
        // 被照的玩家自己也要收到反馈；给生物照射时不需要。
        if (target instanceof ServerPlayer other && other != user) {
            other.displayClientMessage(Component.translatable("message.doraemon_gadgets.adaptation_light.adapted"), true);
        }
    }

    private static void playSounds(ServerLevel level, Player user, LivingEntity target) {
        sound(level, user.getX(), user.getEyeY() - 0.2D, user.getZ(), SoundEvents.CONDUIT_ACTIVATE, 0.7F, 1.9F);
        double x = target.getX();
        double y = target.getY() + target.getBbHeight() * 0.5D;
        double z = target.getZ();
        // 扫描环从脚底升到头顶，两个提示音跟着扫描走。
        DelayedSounds.schedule(level, 6, x, y, z, SoundEvents.AMETHYST_BLOCK_CHIME, 0.6F, 1.6F);
        DelayedSounds.schedule(level, 14, x, y, z, SoundEvents.AMETHYST_BLOCK_RESONATE, 0.5F, 1.2F);
    }

    private static void sound(Level level, double x, double y, double z, SoundEvent event, float volume, float pitch) {
        level.playSound(null, x, y, z, event, SoundSource.PLAYERS, volume, pitch);
    }

    private AdaptationService() {}
}
