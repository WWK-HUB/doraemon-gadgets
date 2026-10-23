package dev.xiaoye.doraemon.momotaro;

import dev.xiaoye.doraemon.DoraemonGadgets;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** 桃太郎系统的事件接线：骑乘/跟随切换、敌对生物保护主人、驯服同步与 AI 挂载。 */
@Mod.EventBusSubscriber(modid = DoraemonGadgets.MOD_ID)
public final class MomotaroEvents {
    /**
     * 交互优先级：手上有任何物品 → 交给物品自身逻辑（饭团喂食/投掷、大小灯等）；
     * 双手空手右键已驯服的自己的伙伴 → Shift 切换跟随/自由活动，普通右键骑乘。
     * 例外——村民/流浪商人保留原版交易：普通右键=交易，Shift+空手=骑乘，
     * Shift+手持饭团=切换跟随/自由活动（手持饭团普通右键仍是喂食问候）。
     */
    @SubscribeEvent
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (event.getHand() != InteractionHand.MAIN_HAND) return;
        Player player = event.getEntity();
        var target = event.getTarget();
        if (!MomotaroState.isTamed(target) || !MomotaroState.isOwner(target, player)) return;
        if (!player.isAlive() || player.isSpectator() || !target.isAlive()
                || player.distanceToSqr(target) > Math.pow(player.getAttributeValue(net.minecraftforge.common.ForgeMod.ENTITY_REACH.get()) + target.getBbWidth(), 2)) return;
        boolean tradeCapable = target instanceof net.minecraft.world.entity.npc.Villager
                || target instanceof net.minecraft.world.entity.npc.WanderingTrader;
        boolean holdingDumpling = event.getItemStack().is(dev.xiaoye.doraemon.registry.GadgetRegistry.MOMOTARO_DUMPLING.get());
        if (tradeCapable) {
            if (!player.isShiftKeyDown()) return;   // 普通右键：原版交易
            if (!holdingDumpling && !event.getItemStack().isEmpty()) return;   // 手持其他物品：物品逻辑
        } else {
            if (!event.getItemStack().isEmpty()) return;   // 手持物品：物品逻辑
            if (player.isShiftKeyDown() && !player.getOffhandItem().isEmpty()) return;
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (event.getLevel().isClientSide()) return;
        boolean toggle = tradeCapable ? holdingDumpling : player.isShiftKeyDown();
        if (toggle) {
            boolean following = MomotaroState.toggleFollowing(target);
            player.displayClientMessage(Component.translatable(following
                    ? "message.doraemon_gadgets.momotaro.follow"
                    : "message.doraemon_gadgets.momotaro.free"), true);
        } else {
            MomotaroMount.tryMount(player, target);
        }
    }

    /** 吃过饭团的生物永远不把主人当目标；被骑乘期间连自主索敌一起关掉。 */
    @SubscribeEvent
    public static void onChangeTarget(LivingChangeTargetEvent event) {
        if (event.getEntity().level().isClientSide || !(event.getEntity() instanceof Mob mob)) return;
        if (!MomotaroState.isTamed(mob)) return;
        boolean targetIsOwner = event.getNewTarget() instanceof Player player && MomotaroState.isOwner(mob, player);
        if (targetIsOwner || !MomotaroMount.usesNativeRiding(mob) && MomotaroMount.serverRider(mob) != null) event.setNewTarget(null);
    }

    /** 驯服状态跟随实体加载/跨维度恢复，骑乘与跟随目标在这里重新挂载。 */
    @SubscribeEvent
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide || !(event.getEntity() instanceof Mob mob)) return;
        if (MomotaroState.isTamed(mob)) MomotaroAi.attachGoals(mob);
    }

    /** 新观察者（登录/换区/实体加载）立即得知驯服状态。 */
    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof ServerPlayer viewer && event.getTarget() instanceof LivingEntity living
                && MomotaroState.isTamed(living)) {
            MomotaroState.syncTo(viewer, living);
        }
    }

    private MomotaroEvents() {}

    /** Native random/water/anger teleports must not override the owner's active riding input. */
    @SubscribeEvent public static void riddenEndermanTeleport(net.minecraftforge.event.entity.EntityTeleportEvent.EnderEntity event) {
        if(event.getEntity() instanceof net.minecraft.world.entity.monster.EnderMan enderman
                &&!MomotaroMount.usesNativeRiding(enderman)&&MomotaroMount.serverRider(enderman)!=null)event.setCanceled(true);
    }

    @SubscribeEvent public static void protectOwner(net.minecraftforge.event.entity.living.LivingAttackEvent event) {
        if (!event.getEntity().level().isClientSide && event.getEntity() instanceof Player player
                && event.getSource().getEntity() instanceof LivingEntity attacker
                && MomotaroState.isTamed(attacker) && MomotaroState.isOwner(attacker, player)) event.setCanceled(true);
    }
}
