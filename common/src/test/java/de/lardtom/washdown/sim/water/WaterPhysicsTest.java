package de.lardtom.washdown.sim.water;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WaterPhysicsTest {
    private static final double REFERENCE_PUMP = 165.0;
    private static final double TICK = 0.05;

    @Test
    void recoilMatchesReferenceModes() {
        double foam = WaterPhysics.recoil(SprayMode.FOAM.flow(), SprayMode.FOAM.bar());
        double rinse = WaterPhysics.recoil(SprayMode.RINSE.flow(), SprayMode.RINSE.bar());
        double high = WaterPhysics.recoil(SprayMode.HIGH.flow(), SprayMode.HIGH.bar());
        System.out.printf("Rückstoß: Schaum %.1f N, Normal %.1f N, Hoch %.1f N%n", foam, rinse, high);
        assertEquals(17.0, foam, 17.0 * 0.04);
        assertEquals(52.0, rinse, 52.0 * 0.04);
        assertEquals(82.0, high, 82.0 * 0.04);
    }

    @Test
    void referenceConditionGivesTableValues() {
        for (SprayMode mode : new SprayMode[]{SprayMode.FOAM, SprayMode.RINSE, SprayMode.HIGH}) {
            WaterPhysics.Flow flow = WaterPhysics.solve(mode, REFERENCE_PUMP, 0.0, 30.0);
            assertEquals(mode.bar(), flow.bar(), 1.0e-9, mode.name());
            assertEquals(mode.flow(), flow.litersPerMinute(), 1.0e-9, mode.name());
            assertFalse(flow.limited(), mode.name());
        }
        assertEquals(0.0, WaterPhysics.solve(SprayMode.OFF, REFERENCE_PUMP, 0.0, 30.0).bar());
    }

    @Test
    void nozzlePressureFallsWithHeight() {
        double pump = 150.0;
        double last = Double.POSITIVE_INFINITY;
        StringBuilder line = new StringBuilder("HOCH bei 150 bar Pumpendruck:");
        for (int h = 0; h <= 60; h += 10) {
            WaterPhysics.Flow flow = WaterPhysics.solve(SprayMode.HIGH, pump, h, 30.0);
            line.append(String.format(" %d m %.1f bar", h, flow.bar()));
            assertTrue(flow.bar() < last, "Druck sinkt nicht bei " + h + " m");
            assertTrue(flow.limited());
            last = flow.bar();
        }
        System.out.println(line);
        double ground = WaterPhysics.solve(SprayMode.HIGH, pump, 0.0, 30.0).bar();
        double high = WaterPhysics.solve(SprayMode.HIGH, pump, 40.0, 30.0).bar();
        assertEquals(4.0, ground - high, 0.6, "etwa 1 bar je 10 m");
        double defaultTop = WaterPhysics.solve(SprayMode.HIGH, WaterPhysics.PUMP_DEFAULT, 60.0, 30.0).bar();
        assertTrue(defaultTop < SprayMode.HIGH.bar(), "Standardpumpe in 60 m am Limit");
        double shortHose = WaterPhysics.solve(SprayMode.HIGH, pump, 20.0, 10.0).bar();
        double longHose = WaterPhysics.solve(SprayMode.HIGH, pump, 20.0, 60.0).bar();
        assertTrue(longHose < shortHose, "Leitungsverlust fehlt");
        assertEquals(0.0, WaterPhysics.solve(SprayMode.RINSE, 20.0, 300.0, 30.0).bar());
    }

    @Test
    void softStartRampsAndHardStartSurges() {
        WaterPhysics.Flow target = WaterPhysics.solve(SprayMode.RINSE, REFERENCE_PUMP, 0.0, 30.0);
        SprayValve soft = new SprayValve();
        double half = 0.0;
        double max = 0.0;
        for (int i = 1; i <= 24; i++) {
            soft.update(SprayMode.RINSE, target, true, true, 1.0, TICK);
            max = Math.max(max, soft.recoil());
            if (i == 6) {
                half = soft.bar();
            }
        }
        double full = WaterPhysics.recoil(target.litersPerMinute(), target.bar());
        System.out.printf("Sanftanlauf: nach 0,3 s %.0f bar, Spitze %.1f N (Ziel %.1f N)%n", half, max, full);
        assertEquals(60.0, half, 3.0);
        assertEquals(120.0, soft.bar(), 1.0e-6);
        assertTrue(max <= full + 1.0e-6, "Rampe schießt über");
        SprayValve hard = new SprayValve();
        hard.update(SprayMode.RINSE, target, true, false, 1.0, TICK);
        double first = hard.recoil();
        for (int i = 0; i < 10; i++) {
            hard.update(SprayMode.RINSE, target, true, false, 1.0, TICK);
        }
        System.out.printf("Druckstoß: erster Tick %.1f N, nach 0,55 s %.1f N%n", first, hard.recoil());
        assertTrue(first > full * 1.2, "kein Druckstoß ohne Sanftanlauf");
        assertEquals(full, hard.recoil(), full * 0.02);
        hard.update(SprayMode.OFF, WaterPhysics.Flow.NONE, true, false, 1.0, TICK);
        hard.update(SprayMode.OFF, WaterPhysics.Flow.NONE, true, false, 1.0, TICK);
        assertTrue(hard.recoil() < full * 0.4, "Abschalten zu langsam");
    }

    @Test
    void waterLimitDrainsAndStops() {
        WaterTank tank = new WaterTank(10);
        SprayValve valve = new SprayValve();
        WaterPhysics.Flow target = WaterPhysics.solve(SprayMode.RINSE, REFERENCE_PUMP, 5.0, 30.0);
        double seconds = 0.0;
        double emptyAt = -1.0;
        for (int i = 0; i < 20 * 40; i++) {
            valve.update(SprayMode.RINSE, target, !tank.empty(), true, 1.0, TICK);
            tank.draw(valve.flow() / 60.0 * TICK);
            seconds += TICK;
            if (tank.empty() && emptyAt < 0.0) {
                emptyAt = seconds;
            }
        }
        System.out.printf("Wasserlimit 10 l: leer nach %.1f s, danach %.2f bar, verbraucht %.2f l%n", emptyAt, valve.bar(), tank.used());
        assertTrue(emptyAt > 27.0 && emptyAt < 31.0, "leer nach " + emptyAt);
        assertEquals(0.0, valve.bar(), 1.0e-9);
        assertEquals(10.0, tank.used(), 1.0e-6);
        assertFalse(valve.spraying());
        tank.refill();
        assertEquals(10.0, tank.stored(), 1.0e-9);
        WaterTank unlimited = new WaterTank(0);
        assertEquals(5.0, unlimited.draw(5.0), 1.0e-9);
        assertFalse(unlimited.empty());
        assertTrue(Double.isInfinite(unlimited.liters()));
    }

    @Test
    void lanceAxisMapsToServoRange() {
        assertEquals(0.0, LanceAngle.fromAxis(0.0), 1.0e-9);
        assertEquals(20.0, LanceAngle.fromAxis(1.0), 1.0e-9);
        assertEquals(-40.0, LanceAngle.fromAxis(-1.0), 1.0e-9);
        assertEquals(3, LanceAngle.preset(-35.0));
        assertEquals(-40.0, LanceAngle.clamp(-90.0), 1.0e-9);
    }
}
