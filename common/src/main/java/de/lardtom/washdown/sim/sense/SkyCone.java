package de.lardtom.washdown.sim.sense;

import org.joml.Vector3d;
import org.joml.Vector3dc;

public final class SkyCone {
    public static final double RANGE = 64.0;
    public static final double[] RING_DEG = {25.0, 50.0};
    public static final int RING_RAYS = 8;

    private SkyCone() {
    }

    public static int rays() {
        return 1 + RING_DEG.length * RING_RAYS;
    }

    public static double scan(RayCaster caster, Vector3dc origin) {
        Vector3d dir = new Vector3d(0.0, 1.0, 0.0);
        int open = caster.cast(origin, dir, RANGE) >= RANGE ? 1 : 0;
        for (int ring = 0; ring < RING_DEG.length; ring++) {
            double zenith = Math.toRadians(RING_DEG[ring]);
            for (int i = 0; i < RING_RAYS; i++) {
                double az = 2.0 * Math.PI * (i + 0.5 * ring) / RING_RAYS;
                dir.set(Math.sin(zenith) * Math.cos(az), Math.cos(zenith), Math.sin(zenith) * Math.sin(az));
                if (caster.cast(origin, dir, RANGE) >= RANGE) {
                    open++;
                }
            }
        }
        return open / (double) rays();
    }
}
