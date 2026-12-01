package de.lardtom.washdown.sim.water;

import org.joml.Vector3d;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

class JetSimTest {
    private static final double TICK = 0.05;

    private record Result(double share, double meanBar, double maxRadius, double meanRadius) {
    }

    private static Result wall(double distance, SprayMode mode, Nozzle nozzle, AirField air) {
        JetSim jet = new JetSim(7L);
        double[] sums = new double[4];
        JetSim.World world = (x0, y0, z0, x1, y1, z1) -> {
            double plane = -distance;
            if (z0 > plane && z1 <= plane) {
                return new JetSim.Contact((z0 - plane) / (z0 - z1), 0.0, 0.0, 1.0, null);
            }
            return null;
        };
        JetSim.Sink sink = hit -> {
            sums[0] += hit.waterKg();
            sums[1] += hit.waterKg() * hit.impactBar();
            sums[2] = Math.max(sums[2], hit.radius());
            sums[3] += hit.waterKg() * hit.radius();
        };
        Vector3d origin = new Vector3d(0.0, 20.0, 0.0);
        Vector3d dir = new Vector3d(0.0, 0.0, -1.0);
        Vector3d right = new Vector3d(1.0, 0.0, 0.0);
        Vector3d still = new Vector3d();
        int packets = mode == SprayMode.HIGH ? 10 : mode == SprayMode.FOAM ? 6 : 8;
        for (int i = 0; i < 20; i++) {
            jet.emit(origin, dir, right, still, mode.bar(), mode.flow(), nozzle, mode == SprayMode.FOAM, packets, TICK);
            jet.step(TICK, world, air, sink);
        }
        for (int i = 0; i < 60 && jet.count() > 0; i++) {
            jet.step(TICK, world, air, sink);
        }
        double share = sums[0] / jet.emittedKg();
        return new Result(share, sums[0] > 0.0 ? sums[1] / sums[0] : 0.0, sums[2], sums[0] > 0.0 ? sums[3] / sums[0] : 0.0);
    }

    @Test
    void normalJetReachesWallAtThreeMetres() {
        Result near = wall(3.0, SprayMode.RINSE, Nozzle.ROTOR, AirField.STILL);
        Result far = wall(12.0, SprayMode.RINSE, Nozzle.ROTOR, AirField.STILL);
        System.out.printf("NORMAL Rotordüse: 3 m %.0f %% Wasser, %.0f bar, Fleck %.2f m; 12 m %.0f %% Wasser, %.1f bar%n", near.share() * 100.0,
                near.meanBar(), near.meanRadius(), far.share() * 100.0, far.meanBar());
        assertTrue(near.share() > 0.9, "3 m: zu wenig Wasser an der Wand");
        assertTrue(near.meanBar() > 40.0, "3 m: zu wenig Druck an der Wand");
        assertTrue(far.meanBar() < 5.0, "12 m: Strahl trägt noch zu viel");
        assertTrue(far.share() < 0.6, "12 m: zu viel Wasser kommt an");
        assertTrue(far.meanBar() < near.meanBar() * 0.1);
    }

    @Test
    void nozzlesDiffer() {
        Result point = wall(3.0, SprayMode.HIGH, Nozzle.POINT, AirField.STILL);
        Result rotor = wall(3.0, SprayMode.HIGH, Nozzle.ROTOR, AirField.STILL);
        Result fan = wall(3.0, SprayMode.HIGH, Nozzle.FAN_40, AirField.STILL);
        Result foam = wall(3.0, SprayMode.FOAM, Nozzle.ROTOR, AirField.STILL);
        System.out.printf("HOCH 3 m: Punkt %.0f bar, Rotor %.0f bar, Fächer 40° %.0f bar, Schaum %.0f bar%n", point.meanBar(), rotor.meanBar(),
                fan.meanBar(), foam.meanBar());
        assertTrue(point.meanBar() >= rotor.meanBar() * 0.95);
        assertTrue(fan.meanBar() < rotor.meanBar() * 0.5, "Fächer zu hart");
        assertTrue(fan.maxRadius() > 0.0);
        assertTrue(foam.meanBar() < 25.0, "Schaum zu hart");
    }

    @Test
    void downwashBendsFineSprayMore() {
        AirField downwash = (x, y, z, out) -> out.set(0.0, z < -0.3 && z > -1.5 ? -12.0 : 0.0, 0.0);
        double[] drop = new double[2];
        for (int k = 0; k < 2; k++) {
            Nozzle nozzle = k == 0 ? Nozzle.POINT : Nozzle.FAN_40;
            JetSim jet = new JetSim(3L);
            double[] y = {0.0, 0.0};
            JetSim.World world = (x0, y0, z0, x1, y1, z1) -> z0 > -3.0 && z1 <= -3.0 ? new JetSim.Contact((z0 + 3.0) / (z0 - z1), 0, 0, 1, null) : null;
            for (int i = 0; i < 10; i++) {
                jet.emit(new Vector3d(0, 20, 0), new Vector3d(0, 0, -1), new Vector3d(1, 0, 0), new Vector3d(), 120.0, 21.0, nozzle, false, 8, TICK);
                jet.step(TICK, world, downwash, hit -> {
                    y[0] += hit.waterKg() * hit.y();
                    y[1] += hit.waterKg();
                });
            }
            drop[k] = 20.0 - y[0] / y[1];
        }
        System.out.printf("Abwind: Punktstrahl sinkt %.2f m, Fächer 40° %.2f m bis zur Wand in 3 m%n", drop[0], drop[1]);
        assertTrue(drop[1] > drop[0] * 2.0, "Abwind verweht den Fächer nicht stärker");
    }
}
