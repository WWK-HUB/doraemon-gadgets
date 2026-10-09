package dev.xiaoye.doraemon.gravitypaint;

/** 重力油漆的全部可调数值集中在这里。 */
public final class GravityPaintTuning {
    /** 物品最大耐久度：每刷一个方块面消耗 1 点。 */
    public static final int MAX_DURABILITY = 384;
    /** 品红覆盖层沿面法向量外移的距离，避免与原方块纹理 Z-Fighting。 */
    public static final double OVERLAY_OFFSET = 0.0025D;
    /** 判定「贴着某个油漆面」的最大间隙。 */
    public static final double CONTACT_EPS = 0.08D;
    /** 切换主观地面时允许的最大间隙（比 CONTACT_EPS 更严格，避免隔空吸附）。 */
    public static final double SWITCH_EPS = 0.12D;
    /** 已锁定表面：垂直方向离开这么远才放弃（要能容纳一次原版跳跃约 1.25 格）。 */
    public static final double KEEP_DISTANCE = 1.8D;
    /** 玩家可在主观竖直方向离面更远后再落回，以容纳跳跃提升和真实的主观坠落。 */
    public static final double PLAYER_KEEP_DISTANCE = 4.0D;
    /** 已锁定表面：沿平面方向超出这个余量就放弃（走出油漆路径）。 */
    public static final double KEEP_MARGIN = 0.6D;
    /** 切换新表面时沿平面方向允许的重叠余量。 */
    public static final double SWITCH_MARGIN = 0.05D;
    /** 速度朝表面方向至少这么大才算「压向表面」。 */
    public static final double SWITCH_PUSH = 1.0E-4D;
    /** 摄像机（以及第三人称模型）滚转的平滑速率：约 0.3 秒完成一次 90° 切换。 */
    public static final long CAMERA_TRANSITION_NANOS = 300_000_000L;
    /** 覆盖层渲染半径上限（格），超出视距的油漆面不渲染。 */
    public static final int OVERLAY_MIN_RANGE = 64;

    private GravityPaintTuning() {}
}
