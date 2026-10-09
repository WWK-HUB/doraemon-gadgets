package dev.xiaoye.doraemon.momotaro;

import net.minecraft.world.entity.EntityType;
import java.util.Map;

/** 桃太郎饭团参数集中地：驯服反馈、骑乘手感与座位计算都用这里的常量。 */
public final class MomotaroTuning {
    /** 每个饭团的耐久（投掷/喂食各消耗 1 点）。 */
    public static final int MAX_USES = 16;
    /** 投掷初速度（与原版雪球一致）。 */
    public static final float THROW_VELOCITY = 1.5F;
    /** 驯服反馈：超过该距离开始跟随，靠近到该距离停下。 */
    public static final double FOLLOW_START_DISTANCE = 4.0D;
    public static final double FOLLOW_STOP_DISTANCE = 2.5D;
    /** 超过该距离尝试传送到主人身边（原版宠物为 12 格）。 */
    public static final double FOLLOW_TELEPORT_DISTANCE = 14.0D;
    /** 骑乘速度 = 实体自身移动速度属性 × 该生物最大 Goal 速度 × 该全局倍率。 */
    public static final float RIDE_SPEED_MULTIPLIER = 1.0F;
    /** 侧移输入系数，与原版马一致（方向键基本不参与前进）。 */
    public static final float RIDE_STRAFE_FACTOR = 0.5F;
    /** 倒退系数：坐骑倒退应当比前进慢。 */
    public static final float RIDE_BACKWARD_FACTOR = 0.25F;
    /** 鱿鱼原版随机游动向量约 0.2 格/tick；骑乘保持较快的触手游泳。 */
    public static final float RIDE_SQUID_SWIM_SPEED = 0.30F;
    public static final double RIDE_FLY_MIN_SPEED = 0.18D;
    public static final double RIDE_FLY_TURN_RESPONSE = 0.55D;
    public static final double RIDE_FLY_IDLE_DAMPING = 0.6D;
    /** 骑手下沉量 = 骑手身高 × 系数，保证「坐进」背部而不是悬空。 */
    public static final double RIDER_SINK_FACTOR = 0.2D;
    /** 下沉量上限：巨型骑手也不会陷进生物太多。 */
    public static final double RIDER_SINK_MAX = 0.45D;
    /** 驯服时喷洒的爱心与进食粒子数量。 */
    public static final int HEART_PARTICLES = 3;
    public static final int EAT_PARTICLES = 8;
    /** Boss 与其他无法安全驯服的生物类型。 */
    public static final java.util.Set<EntityType<?>> UNAFFECTABLE =
            java.util.Set.of(EntityType.ENDER_DRAGON, EntityType.WITHER);
    /** 个别实体的座位 y 修正（格）。实测发现某类生物座位不合适时在这里补充，不动通用公式。 */
    private static final Map<EntityType<?>, Double> SEAT_Y_OFFSETS = Map.of();

    public static double seatOffset(EntityType<?> type) {
        return SEAT_Y_OFFSETS.getOrDefault(type, 0.0D);
    }

    private MomotaroTuning() {}
}
