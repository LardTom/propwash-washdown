package de.lardtom.washdown.sim.water;

public final class LanceAngle {
    public static final double MAX_UP = 20.0;
    public static final double MAX_DOWN = -40.0;
    public static final double GROUND_DOWN = -10.0;
    public static final double GROUND_CLEARANCE = 0.02;
    public static final double[] PRESETS = {0.0, 20.0, -20.0, -40.0};

    private LanceAngle() {
    }

    public static double clamp(double degrees) {
        return Math.max(MAX_DOWN, Math.min(MAX_UP, degrees));
    }

    public static double lowest(double groundDistance, double pivotHeight, double length) {
        double drop = Math.max(0.0, groundDistance) + pivotHeight - GROUND_CLEARANCE;
        double down = length > 0.0 ? Math.toDegrees(Math.asin(Math.max(0.0, Math.min(1.0, drop / length)))) : -MAX_DOWN;
        return -Math.max(-GROUND_DOWN, Math.min(-MAX_DOWN, down));
    }

    public static double fromAxis(double value) {
        double v = Math.max(-1.0, Math.min(1.0, value));
        return v >= 0.0 ? v * MAX_UP : -v * MAX_DOWN;
    }

    public static int preset(double degrees) {
        int best = 0;
        for (int i = 1; i < PRESETS.length; i++) {
            if (Math.abs(PRESETS[i] - degrees) < Math.abs(PRESETS[best] - degrees)) {
                best = i;
            }
        }
        return best;
    }
}
