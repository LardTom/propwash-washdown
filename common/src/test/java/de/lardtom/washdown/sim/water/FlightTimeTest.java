package de.lardtom.washdown.sim.water;

import de.lardtom.washdown.sim.Controls;
import de.lardtom.washdown.sim.CopterSim;
import de.lardtom.washdown.sim.CopterSpec;
import de.lardtom.washdown.sim.Environment;
import de.lardtom.washdown.sim.FlightMode;
import de.lardtom.washdown.sim.PointLoad;
import de.lardtom.washdown.sim.tether.Obstacles;
import org.joml.Vector3d;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FlightTimeTest {
    private static final double TICK = 0.05;

    private static double minutes(SprayMode mode, boolean hoseOn) {
        CopterSpec spec = CopterSpec.wd4();
        CopterSim sim = new CopterSim(spec);
        sim.resetLevel(0.0);
        sim.setPosition(0.0, 20.0, 0.0);
        sim.arm(true);
        for (int i = 0; i < sim.rotorCount(); i++) {
            sim.setRotorSpeed(i, 0.5);
        }
        sim.setMode(FlightMode.POSITION);
        HoseChain hose = new HoseChain(spec.hosePort());
        if (hoseOn) {
            hose.setAllObstacles(Obstacles.floor(0.0));
            hose.attach(new Vector3d(0.5, 0.6, 0.0), 30.0, sim.pointWorld(spec.hosePort(), new Vector3d()));
            sim.addLoad(hose);
        }
        WaterPhysics.Flow flow = WaterPhysics.solve(mode, WaterPhysics.PUMP_DEFAULT, 20.0, 30.0);
        PointLoad recoil = PointLoad.body(spec.lancePivot()).set(0.0, 0.0, WaterPhysics.recoil(flow.litersPerMinute(), flow.bar()));
        sim.addLoad(recoil);
        Environment env = Environment.AIR.withGround(20.0, false);
        for (int i = 0; i < 20 * 8; i++) {
            hose.beginTick();
            sim.tick(Controls.HOLD, env, TICK);
            hose.endTick();
        }
        double start = sim.energyJoules();
        int ticks = 20 * 10;
        for (int i = 0; i < ticks; i++) {
            hose.beginTick();
            sim.tick(Controls.HOLD, env, TICK);
            hose.endTick();
        }
        double power = (start - sim.energyJoules()) / (ticks * TICK);
        return spec.batteryJoules() / power / 60.0;
    }

    @Test
    void cleaningFlightTimeIsRealistic() {
        double hover = minutes(SprayMode.OFF, false);
        double hose = minutes(SprayMode.OFF, true);
        double rinse = minutes(SprayMode.RINSE, true);
        double high = minutes(SprayMode.HIGH, true);
        System.out.printf("Flugzeit WD-4 (2 x %.2f kWh): Schweben %.1f min, mit 30-m-Schlauch in 20 m %.1f min, dazu NORMAL %.1f min, HOCH %.1f min%n",
                CopterSpec.wd4().batteryKwh() / 2.0, hover, hose, rinse, high);
        assertTrue(hover > hose, "Schlauch kostet keine Flugzeit");
        assertEquals(22.0, hose, 1.5, "Flugzeit mit Kit und Schlauch");
        for (double t : new double[]{rinse, high}) {
            assertTrue(t >= 18.0 && t <= 25.0, "Flugzeit beim Sprühen " + t);
        }
        assertTrue(hover <= 45.0, "Schwebezeit " + hover);
    }
}
