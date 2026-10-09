package dev.xiaoye.doraemon.takecopter;

/** All speeds in blocks/tick; acceleration in blocks/tick^2 (20 ticks/second). */
public final class FlightTuning {
    public static final double NET_UP_ACCELERATION = 0.04;
    public static final double MAX_UP_SPEED = 0.32;
    // Unbuffed sprint on ordinary flat ground is approximately 5.612 blocks/second.
    public static final double NORMAL_SPRINT_BLOCKS_PER_SECOND = 5.612;
    public static final double HORIZONTAL_SPEED_MULTIPLIER = 2.0;
    public static final double MAX_HORIZONTAL_SPEED = NORMAL_SPRINT_BLOCKS_PER_SECOND * HORIZONTAL_SPEED_MULTIPLIER / 20.0;
    public static final double HORIZONTAL_ACCELERATION = 0.04;
    // Include vanilla air control in the cap; sprint/diagonal input must not bypass it.
    public static final double VANILLA_AIR_ACCELERATION = 0.02;
    public static final double VANILLA_SPRINT_FACTOR = 1.3;
    public static final double VANILLA_INPUT_DAMPING = 0.98;
    public static final double VANILLA_HORIZONTAL_DRAG = 0.91;
    public static final double VANILLA_GRAVITY = 0.08;
    public static final double VANILLA_VERTICAL_DRAG = 0.98;
    public static final double GROUNDED_SPEED = 0.0;
    public static final double CEILING_SPEED = 0.0;
    public static final int INPUT_HEARTBEAT_TICKS = 5;
    public static final int INPUT_TIMEOUT_TICKS = 15;
    // Keep vanilla air friction and descent; do not grant creative flight.
    public static final float ROTOR_RADIANS_PER_TICK = 1.8F;
    public static final float HEAD_MODEL_SCALE = 1.45F;
    private FlightTuning() {}
}
