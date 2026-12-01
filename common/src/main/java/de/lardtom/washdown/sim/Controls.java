package de.lardtom.washdown.sim;

public record Controls(double roll, double pitch, double yaw, double throttle) {
    public static final Controls NEUTRAL = new Controls(0.0, 0.0, 0.0, 0.0);
    public static final Controls HOLD = new Controls(0.0, 0.0, 0.0, 0.5);

    public Controls {
        roll = clamp(roll, -1.0, 1.0);
        pitch = clamp(pitch, -1.0, 1.0);
        yaw = clamp(yaw, -1.0, 1.0);
        throttle = clamp(throttle, 0.0, 1.0);
    }

    private static double clamp(double v, double lo, double hi) {
        return Double.isFinite(v) ? Math.max(lo, Math.min(hi, v)) : 0.0;
    }
}
