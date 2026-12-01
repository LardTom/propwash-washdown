package de.lardtom.washdown.sim.sense;

import org.joml.Vector3d;
import org.joml.Vector3dc;

public final class SensorCone {
    public static final double RANGE = 40.0;
    public static final double WIDTH_DEG = 60.0;
    public static final double HEIGHT_DEG = 40.0;
    public static final double FLOOR_MARGIN = 0.15;
    private static final int COLUMNS = 5;
    private static final int ROWS = 3;

    private SensorCone() {
    }

    public static double scan(RayCaster caster, Vector3dc origin, double forwardX, double forwardZ, double heightAboveFloor) {
        double length = Math.hypot(forwardX, forwardZ);
        if (length < 1.0e-9) {
            return Double.POSITIVE_INFINITY;
        }
        double fx = forwardX / length;
        double fz = forwardZ / length;
        double rx = -fz;
        double rz = fx;
        Vector3d dir = new Vector3d();
        double best = Double.POSITIVE_INFINITY;
        for (int row = 0; row < ROWS; row++) {
            double el = Math.toRadians(-HEIGHT_DEG * 0.5 + HEIGHT_DEG * row / (ROWS - 1));
            for (int col = 0; col < COLUMNS; col++) {
                double az = Math.toRadians(-WIDTH_DEG * 0.5 + WIDTH_DEG * col / (COLUMNS - 1));
                double horizontal = Math.cos(el);
                dir.set(horizontal * (Math.cos(az) * fx + Math.sin(az) * rx), Math.sin(el), horizontal * (Math.cos(az) * fz + Math.sin(az) * rz));
                double hit = caster.cast(origin, dir, RANGE);
                if (dir.y < 0.0 && hit * -dir.y >= heightAboveFloor - FLOOR_MARGIN) {
                    continue;
                }
                if (hit < RANGE && hit < best) {
                    best = hit;
                }
            }
        }
        return best;
    }
}
