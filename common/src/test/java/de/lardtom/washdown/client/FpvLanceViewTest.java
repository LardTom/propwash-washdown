package de.lardtom.washdown.client;

import de.lardtom.washdown.drone.DroneType;
import de.lardtom.washdown.sim.CopterSpec;
import de.lardtom.washdown.sim.FramePoint;
import de.lardtom.washdown.sim.water.LanceAngle;
import org.junit.jupiter.api.Test;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertTrue;

class FpvLanceViewTest {
    private static final double ASPECT = 16.0 / 9.0;

    private static double[] screen(double fovDegrees, double angle) {
        CopterSpec spec = CopterSpec.wd4();
        DroneType.FpvMount mount = DroneType.WD4.fpv();
        FramePoint tip = spec.nozzleAt(angle);
        double x = tip.x() - mount.x();
        double y = tip.y() + spec.comHeight() - mount.y();
        double z = tip.z() - mount.z();
        double t = Math.toRadians(mount.tilt());
        double forward = -z * Math.cos(t) - y * Math.sin(t);
        double up = y * Math.cos(t) - z * Math.sin(t);
        double half = Math.tan(Math.toRadians(fovDegrees / 2.0));
        return new double[]{x / forward / (half * ASPECT), up / forward / half, forward};
    }

    @Test
    void lanceTipStaysInViewAtEveryAngle() {
        for (double fov : new double[]{70.0, 78.0, 90.0}) {
            for (double angle = LanceAngle.MAX_DOWN; angle <= LanceAngle.MAX_UP; angle += 5.0) {
                double[] p = screen(fov, angle);
                String at = String.format(Locale.ROOT, "FOV %.0f, Lanze %.0f°: %.2f/%.2f", fov, angle, p[0], p[1]);
                assertTrue(p[2] > 0.3, "Spitze nicht vor der Kamera, " + at);
                assertTrue(Math.abs(p[0]) < 0.9 && Math.abs(p[1]) < 0.9, "Spitze nicht im Bild, " + at);
            }
        }
    }

    @Test
    void lanceTipMovesWithTheAngle() {
        double last = Double.POSITIVE_INFINITY;
        for (double angle : new double[]{20.0, 0.0, -20.0, -40.0}) {
            double y = screen(70.0, angle)[1];
            assertTrue(y < last - 0.2, "Spitze wandert bei " + angle + "° nicht deutlich nach unten");
            last = y;
        }
    }
}
