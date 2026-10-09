package dev.xiaoye.doraemon.adaptationlight;

/** 适应灯的全部数值集中在这里，方便单独调整。 */
public final class AdaptationTuning {
    /** ADAPTATION_LIGHT_RANGE：普通右键对其他单位时的最远照射距离（格）。 */
    public static final double RANGE = 10.0D;
    /** ADAPTATION_DURATION_TICKS：一次照射给到的环境适应时间，10 分钟。 */
    public static final int DURATION_TICKS = 12000;
    /** ADAPTATION_LIGHT_COOLDOWN_TICKS：使用冷却，避免连续右键刷状态和网络包。 */
    public static final int COOLDOWN_TICKS = 15;
    /** 灯口到目标的光束持续时间。 */
    public static final int BEAM_TICKS = 8;
    /** 身体扫描（光环从脚底升到头顶）的持续时间。 */
    public static final int SCAN_TICKS = 20;
    /** 剩余时间少于这个值时提示一次「即将结束」，不做倒计时刷屏。 */
    public static final int ENDING_WARNING_TICKS = 200;
    /** 适应期间每 tick 退回的冻结进度：冻结不会累积，已经冻结的会快速恢复。 */
    public static final int FROST_RECOVERY_PER_TICK = 10;
    /** 环境适应 Buff 的颜色：青绿色。 */
    public static final int EFFECT_COLOR = 0x3FD9C4;
    /** Buff 结束时的消散粒子数量。 */
    public static final int END_PARTICLE_COUNT = 16;

    private AdaptationTuning() {}
}
