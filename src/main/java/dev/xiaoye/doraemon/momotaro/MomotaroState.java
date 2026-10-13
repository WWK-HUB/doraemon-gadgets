package dev.xiaoye.doraemon.momotaro;

import dev.xiaoye.doraemon.network.MomotaroNetwork;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.player.Player;
import java.util.UUID;
import java.util.function.IntFunction;

/**
 * 桃太郎驯服状态。服务端唯一真值存在实体 ForgeData（随实体存档持久化），
 * 客户端只持有「哪个实体被驯服 + 主人是谁」的轻量同步，用于骑乘座位计算与右键交互判定。
 */
public final class MomotaroState {
    private static final String DATA_KEY = "doraemon_gadgets_momotaro";
    private static final String TAMED_KEY = "Tamed";
    private static final String OWNER_KEY = "Owner";
    private static final String STAYING_KEY = "Staying";
    private static final String FOLLOWING_KEY = "Following";
    private static final String RIDE_SPEED_KEY = "RideSpeed";
    /** 客户端由 {@code ClientMomotaroState} 注入的 entity id -> 主人 UUID 查询。 */
    private static volatile IntFunction<UUID> clientLookup = id -> null;

    public static void installClientLookup(IntFunction<UUID> lookup) {
        clientLookup = lookup;
    }

    public static boolean isTamed(Entity entity) {
        if (!(entity instanceof LivingEntity)) return false;
        if (entity.level().isClientSide) return clientLookup.apply(entity.getId()) != null;
        return entity.getPersistentData().contains(DATA_KEY) && data(entity).getBoolean(TAMED_KEY);
    }

    public static UUID ownerUuid(Entity entity) {
        if (entity == null) return null;
        if (entity.level().isClientSide) return clientLookup.apply(entity.getId());
        CompoundTag tag = data(entity);
        return tag.hasUUID(OWNER_KEY) ? tag.getUUID(OWNER_KEY) : null;
    }

    public static boolean isOwner(Entity entity, Player player) {
        return player != null && player.getUUID().equals(ownerUuid(entity));
    }

    /** Legacy API: Staying now maps to free roaming; the old NBT key is retained for migration. */
    public static boolean isStaying(Entity entity) {
        if (entity == null) return false;
        if (entity.level().isClientSide) return false;
        return !isFollowing(entity);
    }

    public static boolean isFollowing(Entity entity) {
        if (entity == null || entity.level().isClientSide) return false;
        CompoundTag tag = data(entity);
        return tag.contains(FOLLOWING_KEY) ? tag.getBoolean(FOLLOWING_KEY) : !tag.getBoolean(STAYING_KEY);
    }

    public static void setFollowing(Entity entity, boolean following) {
        if (entity.level().isClientSide) return;
        CompoundTag tag = data(entity);
        tag.putBoolean(FOLLOWING_KEY, following);
        tag.putBoolean(STAYING_KEY, !following);
        entity.getPersistentData().put(DATA_KEY, tag);
        if (entity instanceof Mob mob) MomotaroFollowGoal.modeChanged(mob);
    }

    public static boolean toggleFollowing(Entity entity) {
        boolean next = !isFollowing(entity);
        setFollowing(entity, next);
        return next;
    }

    public static void setStaying(Entity entity, boolean staying) {
        setFollowing(entity, !staying);
    }

    public static boolean toggleStaying(Entity entity) {
        boolean next = !isStaying(entity);
        setStaying(entity, next);
        return next;
    }

    /** 骑乘速度倍率：驯服时按该生物自己的 Goal（逃跑/攻击等）取最大值存档，无记录按 1.0。 */
    public static double rideSpeedMultiplier(Entity entity) {
        if (entity == null || entity.level().isClientSide) return 1.0D;
        CompoundTag tag = data(entity);
        return tag.contains(RIDE_SPEED_KEY) ? Math.max(1.0D, tag.getDouble(RIDE_SPEED_KEY)) : 1.0D;
    }

    public static void setRideSpeedMultiplier(Entity entity, double multiplier) {
        CompoundTag root = entity.getPersistentData();
        CompoundTag tag = root.getCompound(DATA_KEY);
        tag.putDouble(RIDE_SPEED_KEY, multiplier);
        root.put(DATA_KEY, tag);
    }

    /** 写入驯服状态与主人（默认跟随模式），并顺手清除敌意；跨存档重启后由 ForgeData 自动恢复。 */
    public static void tame(LivingEntity target, Player owner) {
        CompoundTag root = target.getPersistentData();
        CompoundTag tag = root.getCompound(DATA_KEY);
        tag.putBoolean(TAMED_KEY, true);
        tag.putUUID(OWNER_KEY, owner.getUUID());
        tag.putBoolean(STAYING_KEY, false);
        tag.putBoolean(FOLLOWING_KEY, true);
        root.put(DATA_KEY, tag);
        clearHostility(target);
        if (target instanceof Mob mob) MomotaroAi.attachGoals(mob);
        MomotaroNetwork.tamed(target, true, owner.getUUID());
    }

    /** 吃下饭团后立刻停止敌对：清目标、清怒气、取消苦力怕点燃。 */
    private static void clearHostility(LivingEntity target) {
        if (target instanceof Creeper creeper) creeper.setSwellDir(-1);
        if (target instanceof NeutralMob neutral) neutral.stopBeingAngry();
        if (target instanceof Mob mob) {
            mob.setTarget(null);
            mob.getNavigation().stop();
        }
    }

    /** 同步一条驯服状态给指定观察者（开始追踪时调用）。 */
    public static void syncTo(ServerPlayer viewer, LivingEntity target) {
        boolean tamed = !target.level().isClientSide && data(target).getBoolean(TAMED_KEY);
        MomotaroNetwork.tamedTo(viewer, target, tamed, ownerUuid(target));
    }

    private static CompoundTag data(Entity entity) {
        return entity.getPersistentData().getCompound(DATA_KEY);
    }

    private MomotaroState() {}
}
