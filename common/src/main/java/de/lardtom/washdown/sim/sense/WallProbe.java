package de.lardtom.washdown.sim.sense;

import org.joml.Vector3d;
import org.joml.Vector3dc;

public final class WallProbe {
    public static final int RAYS = 12;

    private WallProbe() {
    }

    public static Hit scan(RayCaster caster, Vector3dc origin, double clearanceRadius, double reach) {
        Vector3d dir = new Vector3d();
        double max = clearanceRadius + reach;
        double best = Double.POSITIVE_INFINITY;
        double bx = 0.0;
        double bz = 0.0;
        for (int i = 0; i < RAYS; i++) {
            double az = 2.0 * Math.PI * i / RAYS;
            dir.set(Math.cos(az), 0.0, Math.sin(az));
            double hit = caster.cast(origin, dir, max);
            if (hit < max && hit < best) {
                best = hit;
                bx = dir.x;
                bz = dir.z;
            }
        }
        if (!Double.isFinite(best)) {
            return Hit.NONE;
        }
        return new Hit(Math.max(0.0, best - clearanceRadius), bx, bz);
    }

    public record Hit(double distance, double towardX, double towardZ) {
        public static final Hit NONE = new Hit(Double.POSITIVE_INFINITY, 0.0, 0.0);
    }
}
