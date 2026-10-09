package dev.xiaoye.doraemon.takecopter;

/** Pure tick math, shared by server and local prediction. */
public final class FlightPhysics {
    public static double nextLiftVelocity(double current, boolean grounded, boolean ceiling) {
        double start = grounded ? FlightTuning.GROUNDED_SPEED : current;
        if (ceiling && start > 0) start = FlightTuning.CEILING_SPEED;
        // A fall begins at its current negative Vy; never teleport to a minimum speed.
        return Math.min(FlightTuning.MAX_UP_SPEED, start + FlightTuning.NET_UP_ACCELERATION);
    }
    public static double coast(double current) {
        return (current - FlightTuning.VANILLA_GRAVITY) * FlightTuning.VANILLA_VERTICAL_DRAG;
    }
    public record HorizontalVelocity(double x, double z) {}

    public static float movementInput(float value) {
        return Float.isFinite(value) ? Math.max(-1, Math.min(1, value)) : 0;
    }

    /** Adds bounded thrust, leaving vanilla WASD, friction and external impulses intact. */
    public static HorizontalVelocity horizontalBoost(double x, double z, float strafe, float forward, float yaw, boolean sprinting) {
        double sideways = movementInput(strafe);
        double ahead = movementInput(forward);
        double inputLength = Math.hypot(sideways, ahead);
        double limit = FlightTuning.MAX_HORIZONTAL_SPEED;
        if (inputLength < 1e-6 || Math.hypot(x, z) >= limit) return new HorizontalVelocity(x, z);
        double scale = FlightTuning.HORIZONTAL_ACCELERATION / Math.max(1, inputLength);
        double angle = Math.toRadians(yaw);
        double directionX = sideways * Math.cos(angle) - ahead * Math.sin(angle);
        double directionZ = ahead * Math.cos(angle) + sideways * Math.sin(angle);
        // LivingEntity applies input damping, normalizes diagonals, then adds its
        // native air acceleration AFTER this input hook. Reserve that contribution
        // so the actual movement speed, rather than just our extra boost, is capped.
        double vanillaScale = FlightTuning.VANILLA_AIR_ACCELERATION
                * (sprinting ? FlightTuning.VANILLA_SPRINT_FACTOR : 1)
                * FlightTuning.VANILLA_INPUT_DAMPING
                / Math.max(1, inputLength * FlightTuning.VANILLA_INPUT_DAMPING);
        double vanillaX = directionX * vanillaScale;
        double vanillaZ = directionZ * vanillaScale;
        double nextX = x + directionX * scale + vanillaX;
        double nextZ = z + directionZ * scale + vanillaZ;
        double length = Math.hypot(nextX, nextZ);
        if (length > limit) { nextX *= limit / length; nextZ *= limit / length; }
        return new HorizontalVelocity(nextX - vanillaX, nextZ - vanillaZ);
    }
    private FlightPhysics() {}
}
