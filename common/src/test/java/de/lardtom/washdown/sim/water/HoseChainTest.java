package de.lardtom.washdown.sim.water;

import de.lardtom.washdown.job.JobStats;
import de.lardtom.washdown.sim.Controls;
import de.lardtom.washdown.sim.CopterSim;
import de.lardtom.washdown.sim.CopterSpec;
import de.lardtom.washdown.sim.Environment;
import de.lardtom.washdown.sim.FlightMode;
import de.lardtom.washdown.sim.PointLoad;
import de.lardtom.washdown.sim.tether.Obstacles;
import de.lardtom.washdown.water.DroneWater;
import org.joml.Vector3d;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HoseChainTest {
    private static final double TICK = 0.05;

    @Test
    void hangingHosePullsWithItsWeight() {
        HoseChain hose = new HoseChain(CopterSpec.wd4().hosePort());
        hose.setAllObstacles(Obstacles.floor(0.0));
        Vector3d port = new Vector3d(3.0, 20.0, 0.0);
        hose.attach(new Vector3d(0.0, 0.6, 0.0), 30.0, port);
        for (int i = 0; i < 20 * 20; i++) {
            hose.beginTick();
            hose.stepKinematic(TICK, port);
            hose.endTick();
        }
        Vector3d f = new Vector3d(hose.tickForce());
        double weight = WaterPhysics.HOSE_KG_PER_M * HoseChain.GRAVITY * port.y;
        int lying = 0;
        for (int i = 0; i < hose.nodes(); i++) {
            if (hose.y(i) < 0.1) {
                lying++;
            }
        }
        System.out.printf("Schlauch 30 m, Anschluss in 20 m: Zug %.1f N senkrecht (hängend %.1f N), %.1f N seitlich, %d Glieder am Boden%n", -f.y, weight,
                Math.hypot(f.x, f.z), lying);
        assertEquals(weight, -f.y, weight * 0.15);
        assertTrue(Math.hypot(f.x, f.z) < 6.0, "seitlicher Zug zu groß");
        assertTrue(lying >= 3, "Schlauch liegt nicht auf");
        for (int i = 0; i < hose.nodes(); i++) {
            assertTrue(hose.y(i) > -0.05, "Glied im Boden: " + hose.y(i));
        }
    }

    private static CopterSim hovering(HoseChain hose, double height, double length) {
        CopterSim sim = new CopterSim(CopterSpec.wd4());
        sim.resetLevel(0.0);
        sim.setPosition(0.0, height, 0.0);
        assertTrue(sim.arm(true));
        for (int i = 0; i < sim.rotorCount(); i++) {
            sim.setRotorSpeed(i, 0.5);
        }
        sim.setMode(FlightMode.POSITION);
        hose.setAllObstacles(Obstacles.floor(0.0));
        hose.attach(new Vector3d(0.5, 0.6, 0.0), length, sim.pointWorld(hose.port(), new Vector3d()));
        sim.addLoad(hose);
        return sim;
    }

    private static Environment air(double height) {
        return Environment.AIR.withGround(height, false).withInfiniteBattery(true);
    }

    @Test
    void positionModeCarriesHangingHose() {
        HoseChain hose = new HoseChain(CopterSpec.wd4().hosePort());
        CopterSim sim = hovering(hose, 20.0, 30.0);
        for (int i = 0; i < 20 * 8; i++) {
            hose.beginTick();
            sim.tick(Controls.HOLD, air(sim.position().y), TICK);
            hose.endTick();
        }
        double x0 = sim.position().x;
        double z0 = sim.position().z;
        double y0 = sim.position().y;
        double drift = 0.0;
        double thrust = 0.0;
        int ticks = 20 * 6;
        for (int i = 0; i < ticks; i++) {
            hose.beginTick();
            sim.tick(Controls.HOLD, air(sim.position().y), TICK);
            hose.endTick();
            drift = Math.max(drift, Math.hypot(sim.position().x - x0, sim.position().z - z0));
            thrust += sim.thrust() / ticks;
        }
        double extra = thrust - sim.mass() * CopterSpec.GRAVITY;
        double share = thrust / sim.availableThrust();
        System.out.printf("P mit 30-m-Schlauch in 20 m: Mehrschub %.1f N, Schlauchzug %.1f N, Schub %.0f %% vom Höchstschub, Drift %.2f m, Höhe %+.2f m%n", extra,
                hose.tension(), share * 100.0, drift, sim.position().y - y0);
        assertTrue(share < 0.8, "zu nah an der Grenzlast: " + share);
        assertTrue(drift < 1.0, "Drift " + drift);
        assertEquals(y0, sim.position().y, 0.5);
        assertTrue(extra > 15.0 && extra < 45.0, "Mehrschub " + extra);
    }

    @Test
    void twentyMetresOfHangingHoseNearTheLimitStillFly() {
        HoseChain hose = new HoseChain(CopterSpec.wd4().hosePort());
        CopterSim sim = hovering(hose, 21.0, 30.0);
        sim.setEnergyFraction(0.15);
        WaterPhysics.Flow flow = WaterPhysics.solve(SprayMode.RINSE, WaterPhysics.PUMP_DEFAULT, 21.0, 30.0);
        PointLoad recoil = PointLoad.body(sim.spec().lancePivot());
        sim.addLoad(recoil);
        Environment env = Environment.AIR.withGround(21.0, false);
        for (int i = 0; i < 20 * 8; i++) {
            hose.beginTick();
            sim.tick(Controls.HOLD, env, TICK);
            hose.endTick();
        }
        double x0 = sim.position().x;
        double z0 = sim.position().z;
        double y0 = sim.position().y;
        double drift = 0.0;
        double height = 0.0;
        double share = 0.0;
        double hanging = 0.0;
        int ticks = 20 * 8;
        for (int i = 0; i < ticks; i++) {
            recoil.set(0.0, 0.0, WaterPhysics.recoil(flow.litersPerMinute(), flow.bar()) * Math.min(1.0, i * TICK / 0.6));
            hose.beginTick();
            sim.tick(Controls.HOLD, env, TICK);
            hose.endTick();
            drift = Math.max(drift, Math.hypot(sim.position().x - x0, sim.position().z - z0));
            height = Math.max(height, Math.abs(sim.position().y - y0));
            share = Math.max(share, sim.thrust() / sim.availableThrust());
        }
        for (int i = 0; i < hose.nodes(); i++) {
            if (hose.y(i) > 0.3) {
                hanging += hose.length() / (hose.nodes() - 1);
            }
        }
        System.out.printf("Grenzlast: %.0f m Schlauch hängen, Akku 15 %%, NORMAL %.1f N: Schub bis %.0f %% vom Höchstschub, Drift %.2f m, Höhe ±%.2f m, TILT LIMIT %s%n",
                hanging, WaterPhysics.recoil(flow.litersPerMinute(), flow.bar()), share * 100.0, drift, height, sim.tiltLimited());
        assertTrue(hanging >= 19.0, "zu wenig Schlauch hängt: " + hanging);
        assertTrue(share < 0.98, "keine Reserve mehr: " + share);
        assertTrue(share > 0.6, "Grenzlast nicht nah: " + share);
        assertTrue(height < 0.6, "Höhe nicht gehalten: " + height);
        assertTrue(drift < 1.5, "Drift " + drift);
    }

    @Test
    void tautHoseLimitsDistance() {
        HoseChain hose = new HoseChain(CopterSpec.wd4().hosePort());
        CopterSim sim = hovering(hose, 5.0, 10.0);
        sim.setMode(FlightMode.ATTITUDE);
        double max = 0.0;
        boolean taut = false;
        for (int i = 0; i < 20 * 15; i++) {
            hose.beginTick();
            sim.tick(new Controls(0.0, 1.0, 0.0, 0.5), air(sim.position().y), TICK);
            hose.endTick();
            Vector3d port = sim.pointWorld(hose.port(), new Vector3d());
            max = Math.max(max, hose.straightDistance(port));
            taut |= hose.taut();
        }
        System.out.printf("Straffer Schlauch 10 m: größter Abstand Pumpe-Anschluss %.2f m, straff %s%n", max, taut);
        assertTrue(taut, "Schlauch wird nie straff");
        assertTrue(max < 10.4, "Drohne entfernt sich zu weit: " + max);
    }

    private static final class Landing {
        private final CopterSpec spec = CopterSpec.wd4();
        private final HoseChain hose = new HoseChain(this.spec.hosePort());
        private final double[] rotorX = new double[4];
        private final double[] rotorZ = new double[4];
        private final JobStats stats = new JobStats();
        private double x;
        private double height;
        private double z;
        private int loopTicks;
        private boolean loop;

        Landing(double pumpDegreesFromArm, double pumpDistance, double startX, double startHeight, double startZ) {
            this.x = startX;
            this.height = startHeight;
            this.z = startZ;
            double a = Math.toRadians(45.0 + pumpDegreesFromArm);
            this.hose.setAllObstacles(Obstacles.floor(0.0));
            this.hose.attach(new Vector3d(pumpDistance * Math.sin(a), 0.66, -pumpDistance * Math.cos(a)), 30.0, this.port());
        }

        static double awayX(double pumpDegreesFromArm) {
            return -Math.sin(Math.toRadians(45.0 + pumpDegreesFromArm));
        }

        static double awayZ(double pumpDegreesFromArm) {
            return Math.cos(Math.toRadians(45.0 + pumpDegreesFromArm));
        }

        private Vector3d port() {
            return new Vector3d(this.x, this.height + this.spec.comHeight() + this.spec.hosePort().y(), this.z);
        }

        private void tick() {
            this.hose.beginTick();
            this.hose.stepKinematic(TICK, this.port());
            this.hose.endTick();
            for (int i = 0; i < this.rotorX.length; i++) {
                this.rotorX[i] = this.x + this.spec.rotors().get(i).x();
                this.rotorZ[i] = this.z + this.spec.rotors().get(i).z();
            }
            this.loop = this.height < DroneWater.LOOP_GROUND
                    && this.hose.loopUnder(this.rotorX, this.rotorZ, this.rotorX.length, this.spec.rotorDiameter() * 0.55, 0.0);
            this.stats.loop(this.loop);
            if (this.loop) {
                this.loopTicks++;
            }
        }

        Landing hold(double seconds) {
            for (int i = 0; i < Math.round(seconds / TICK); i++) {
                this.tick();
            }
            return this;
        }

        Landing fly(double toX, double toHeight, double toZ, double speed) {
            double fromX = this.x;
            double fromHeight = this.height;
            double fromZ = this.z;
            double d = Math.sqrt((toX - fromX) * (toX - fromX) + (toHeight - fromHeight) * (toHeight - fromHeight) + (toZ - fromZ) * (toZ - fromZ));
            int steps = Math.max(1, (int) Math.ceil(d / (speed * TICK)));
            for (int i = 1; i <= steps; i++) {
                double t = i / (double) steps;
                this.x = fromX + (toX - fromX) * t;
                this.height = fromHeight + (toHeight - fromHeight) * t;
                this.z = fromZ + (toZ - fromZ) * t;
                this.tick();
            }
            return this;
        }

        int events() {
            return this.stats.summary(1.0).loops();
        }
    }

    @Test
    void straightHoseIsNoLoopUnderProps() {
        int total = 0;
        for (double degrees : new double[]{0.0, 22.5, 45.0}) {
            Landing landed = new Landing(degrees, 5.0, 0.0, 0.0, 0.0).hold(4.0);
            Landing one = new Landing(degrees, 5.0, 0.0, 0.0, 0.0).hold(2.0).fly(0.0, 1.0, 0.0, 1.0).hold(4.0).fly(0.0, 0.0, 0.0, 0.5).hold(3.0);
            Landing two = new Landing(degrees, 5.0, 0.0, 0.0, 0.0).hold(2.0).fly(0.0, 2.0, 0.0, 1.0).hold(4.0).fly(0.0, 0.0, 0.0, 0.5).hold(3.0);
            System.out.printf("Schlauch gerade, Pumpe 5 m, %4.1f° zum Arm: gelandet %d, 1 m %d, 2 m %d Ereignisse (%d/%d/%d Ticks)%n", degrees, landed.events(),
                    one.events(), two.events(), landed.loopTicks, one.loopTicks, two.loopTicks);
            total += landed.events() + one.events() + two.events();
        }
        assertEquals(0, total, "Fehlalarm bei gerade ausgelegtem Schlauch");
    }

    @Test
    void loopOrHeapUnderARotorWhenLandingIsDetected() {
        for (double degrees : new double[]{0.0, 22.5}) {
            double ux = Landing.awayX(degrees);
            double uz = Landing.awayZ(degrees);
            Landing approach = new Landing(degrees, 5.0, 4.0 * ux, 4.0, 4.0 * uz).hold(3.0).fly(0.0, 0.0, 0.0, 1.0).hold(3.0);
            Landing loop = new Landing(degrees, 5.0, 0.0, 0.0, 0.0).hold(2.0).fly(0.0, 1.5, 0.0, 1.0).fly(3.0 * ux, 1.5, 3.0 * uz, 1.5).fly(0.0, 1.5, 0.0, 1.5)
                    .fly(0.0, 0.0, 0.0, 0.5).hold(3.0);
            Landing heap = new Landing(degrees, 5.0, 0.0, 0.0, 0.0).hold(1.0).fly(0.0, 13.0, 0.0, 3.0).hold(4.0).fly(0.0, 2.5, 0.0, 1.5)
                    .fly(0.5 * ux, 2.5, 0.5 * uz, 0.1).fly(0.5 * ux, 0.0, 0.5 * uz, 0.6).hold(3.0);
            System.out.printf("Schlaufe, %4.1f° zum Arm: Anflug schräg von 4 m %d Ereignisse (%d Ticks, am Ende %s), 3 m weg und zurück %d Ereignisse (%d Ticks, am Ende %s)%n",
                    degrees, approach.events(), approach.loopTicks, approach.loop, loop.events(), loop.loopTicks, loop.loop);
            System.out.printf("Haufen, %4.1f° zum Arm: aus 13 m auf 2,5 m gesunken, 0,5 m versetzt, gelandet: %d Ereignisse (%d Ticks, am Ende %s)%n", degrees,
                    heap.events(), heap.loopTicks, heap.loop);
            assertTrue(approach.events() >= 1, "Schlaufe beim Anflug nicht erkannt, " + degrees + "°");
            assertTrue(approach.loop, "Schlaufe nach der Landung nicht mehr erkannt, " + degrees + "°");
            assertTrue(loop.events() >= 1, "Schlaufe nach Hin und Zurück nicht erkannt, " + degrees + "°");
            assertTrue(heap.events() >= 1 && heap.loop, "Haufen unter dem Rotor nicht erkannt, " + degrees + "°");
        }
    }
}
