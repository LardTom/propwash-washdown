package de.lardtom.washdown.sim.tether;

import org.joml.Vector3d;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HoistSimTest {
    private static final double H = 0.001;

    private static HoistSim pendulum(double length, double angleDeg, double payload, LoadShape shape) {
        HoistSim hoist = new HoistSim(HoistSpec.winch());
        hoist.setLength(length);
        hoist.setPayload(payload, shape);
        double a = Math.toRadians(angleDeg);
        hoist.setHook(new Vector3d(length * Math.sin(a), 100.0 - length * Math.cos(a), 0.0), new Vector3d());
        return hoist;
    }

    private static double period(double length) {
        HoistSim hoist = pendulum(length, 5.0, 50.0, LoadShape.CONTAINER);
        Carrier anchor = Carrier.fixed(new Vector3d(0.0, 100.0, 0.0));
        double last = hoist.hook().x;
        double firstCrossing = -1.0;
        double lastCrossing = -1.0;
        int crossings = 0;
        double t = 0.0;
        while (crossings < 11 && t < 200.0) {
            hoist.step(anchor, Obstacles.NONE, 0.0, H);
            t += H;
            double x = hoist.hook().x;
            if (last > 0.0 && x <= 0.0 || last < 0.0 && x >= 0.0) {
                double frac = last / (last - x);
                double when = t - H + frac * H;
                if (firstCrossing < 0.0) {
                    firstCrossing = when;
                }
                lastCrossing = when;
                crossings++;
            }
            last = x;
        }
        return (lastCrossing - firstCrossing) / ((crossings - 1) / 2.0);
    }

    @Test
    void pendulumPeriodMatchesSmallAngleFormula() {
        for (double length : new double[]{10.0, 30.0}) {
            double expected = 2.0 * Math.PI * Math.sqrt(length / HoistSim.GRAVITY);
            double measured = period(length);
            System.out.printf("Pendel %.0f m: gemessen %.3f s, 2π√(L/g) %.3f s, Abweichung %+.2f %%%n", length, measured, expected,
                    (measured / expected - 1.0) * 100.0);
            assertEquals(expected, measured, expected * 0.05);
        }
    }

    @Test
    void energyNeverGrows() {
        LoadShape frictionless = new LoadShape(0.4375, 0.4375, 0.8, 0.05, 0.0);
        HoistSim hoist = pendulum(10.0, 30.0, 80.0, frictionless);
        Carrier anchor = Carrier.fixed(new Vector3d(0.0, 100.0, 0.0));
        double start = hoist.energy();
        double max = start;
        for (int i = 0; i < 60_000; i++) {
            hoist.step(anchor, Obstacles.NONE, 0.0, H);
            max = Math.max(max, hoist.energy());
        }
        double end = hoist.energy();
        double swing = 82.0 * HoistSim.GRAVITY * 10.0 * (1.0 - Math.cos(Math.toRadians(30.0)));
        System.out.printf("Energie: Start %.3f J, Ende %.3f J, höchstens %.3f J, Pendelenergie %.1f J, Verlust nach 60 s %.2f %%%n",
                start, end, max, swing, (start - end) / swing * 100.0);
        assertTrue(max <= start + 1.0e-6 * swing, "Energie gewachsen um " + (max - start) + " J");
        assertTrue(start - end < 0.10 * swing, "Dämpfung zu groß: " + (start - end) + " J von " + swing + " J");
    }

    @Test
    void staticTensionIsWeight() {
        double payload = 80.0;
        HoistSim hoist = pendulum(12.0, 0.0, payload, LoadShape.CONTAINER);
        Carrier anchor = Carrier.fixed(new Vector3d(0.0, 100.0, 0.0));
        for (int tick = 0; tick < 40; tick++) {
            hoist.beginTick();
            for (int i = 0; i < 50; i++) {
                hoist.step(anchor, Obstacles.NONE, 0.0, H);
            }
            hoist.endTick();
        }
        double weight = (payload + HoistSpec.winch().hookMass()) * HoistSim.GRAVITY;
        System.out.printf("Seilkraft im Stillstand %.2f N, m·g %.2f N%n", hoist.tickTension(), weight);
        assertEquals(weight, hoist.tickTension(), weight * 1.0e-6);
        assertEquals(weight, hoist.tickForce().length(), weight * 1.0e-6);
    }

    @Test
    void slackRopeLetsLoadFall() {
        HoistSim hoist = new HoistSim(HoistSpec.winch());
        hoist.setLength(10.0);
        hoist.setHook(new Vector3d(0.0, 98.0, 0.0), new Vector3d());
        Carrier anchor = Carrier.fixed(new Vector3d(0.0, 100.0, 0.0));
        for (int i = 0; i < 200; i++) {
            hoist.step(anchor, Obstacles.NONE, 0.0, H);
            assertEquals(0.0, hoist.tension(), 1.0e-9);
        }
        assertEquals(-HoistSim.GRAVITY * 0.2, hoist.hookVelocity().y, 0.01);
    }

    @Test
    void loadRestsOnGroundAndWinchSlipsOnOverload() {
        HoistSim hoist = new HoistSim(HoistSpec.winch());
        hoist.setPayload(200.0, LoadShape.CONTAINER);
        hoist.setLength(5.0);
        hoist.setHook(new Vector3d(0.0, 95.8, 0.0), new Vector3d());
        Obstacles ground = Obstacles.floor(95.0);
        Carrier anchor = Carrier.fixed(new Vector3d(0.0, 100.0, 0.0));
        for (int i = 0; i < 500; i++) {
            hoist.step(anchor, ground, 0.0, H);
        }
        assertTrue(hoist.grounded(), "Last steht nicht");
        assertEquals(95.8, hoist.hook().y, 1.0e-6);
        double before = hoist.length();
        boolean slipped = false;
        for (int i = 0; i < 3000; i++) {
            hoist.step(anchor, ground, -1.0, H);
            slipped |= i > 1000 && hoist.slipping();
        }
        double slip = HoistSpec.winch().slipTension(HoistSim.GRAVITY);
        System.out.printf("Überlast 200 kg: Seil %.2f → %.2f m, Seilkraft %.1f N (Rutschgrenze %.1f N), rutscht %s%n", before, hoist.length(),
                hoist.tension(), slip, hoist.slipping());
        assertTrue(slipped && hoist.slipping(), "Kupplung rutscht nicht");
        assertTrue(hoist.tension() <= slip + 1.0e-6);
        assertTrue(hoist.hook().y < 95.9, "Last abgehoben trotz Überlast");
    }

    @Test
    void obstacleSweepStopsOnFloor() {
        Obstacles floor = Obstacles.floor(10.0);
        double[] box = {0.0, 10.5, 0.0, 1.0, 11.0, 1.0};
        Vector3d move = new Vector3d(0.2, -2.0, 0.0);
        boolean[] blocked = new boolean[3];
        assertTrue(floor.sweep(box, move, blocked));
        assertEquals(-0.5, move.y, 1.0e-9);
        assertEquals(0.2, move.x, 1.0e-9);
        assertTrue(blocked[1]);
    }
}
