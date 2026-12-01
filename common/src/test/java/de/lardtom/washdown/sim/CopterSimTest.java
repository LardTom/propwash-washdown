package de.lardtom.washdown.sim;

import de.lardtom.washdown.job.JobStats;
import de.lardtom.washdown.rules.WashdownRules;
import de.lardtom.washdown.sim.sense.SensorCone;
import de.lardtom.washdown.sim.water.LanceAngle;
import de.lardtom.washdown.sim.water.Nozzle;
import de.lardtom.washdown.sim.water.SprayMode;
import de.lardtom.washdown.sim.water.SprayValve;
import de.lardtom.washdown.sim.water.WaterPhysics;
import de.lardtom.washdown.sim.sense.RayCaster;
import org.joml.Vector3d;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CopterSimTest {
    private static final double TICK = 0.05;
    private static final double START_Y = 100.0;

    private static CopterSim airborne(FlightMode mode) {
        CopterSim sim = new CopterSim(CopterSpec.wd4());
        sim.resetLevel(0.0);
        sim.setPosition(0.0, START_Y, 0.0);
        assertTrue(sim.arm(true));
        for (int i = 0; i < sim.rotorCount(); i++) {
            sim.setRotorSpeed(i, 0.49);
        }
        assertTrue(sim.setMode(mode));
        run(sim, Controls.HOLD, Environment.AIR, 6.0);
        return sim;
    }

    private static void run(CopterSim sim, Controls controls, Environment env, double seconds) {
        int ticks = (int) Math.round(seconds / TICK);
        for (int i = 0; i < ticks; i++) {
            sim.tick(controls, env, TICK);
        }
    }

    private static double tilt(CopterSim sim) {
        return Math.toDegrees(Math.acos(Math.min(1.0, sim.orientation().transform(new Vector3d(0, 1, 0)).y)));
    }

    private static double heading(CopterSim sim) {
        Vector3d f = sim.forwardHorizontal(new Vector3d());
        return Math.toDegrees(Math.atan2(-f.x, f.z));
    }

    @Test
    void specMatchesDesign() {
        CopterSpec spec = CopterSpec.wd4();
        CopterSim sim = new CopterSim(spec);
        assertEquals("wd4", spec.id());
        assertEquals("WD-4", spec.label());
        assertEquals(4, spec.rotors().size());
        assertEquals(6.5, spec.emptyMass(), 1.0e-9);
        assertEquals(8.3, spec.operatingMass(), 1.0e-9);
        assertEquals(8.3, sim.mass(), 1.0e-9);
        assertEquals(9.2, spec.maxTakeoffMass(), 1.0e-9);
        assertEquals(16.5 * CopterSpec.GRAVITY, spec.totalMaxThrust(), 1.0e-9);
        assertEquals(0.895, spec.diagonal(), 1.0e-9);
        assertEquals(0.533, spec.rotorDiameter(), 1.0e-9);
        assertEquals(25.0, spec.angleLimitDeg(), 1.0e-9);
        assertEquals(30.0, spec.manualAngleDeg(), 1.0e-9);
        assertEquals(10.0, spec.nav().maxSpeed(), 1.0e-9);
        assertEquals(new FramePoint(0.0, -0.28, -0.85), spec.nozzle());
        assertEquals(new FramePoint(0.0, -0.28, -0.05), spec.lancePivot());
        assertEquals(new FramePoint(0.0, -0.30, 0.0), spec.hosePort());
        assertEquals(0.8, spec.lanceLength(), 1.0e-9);
        assertEquals(0.14, spec.lancePivotHeight(), 1.0e-9);
        FramePoint up = spec.nozzleAt(20.0);
        FramePoint down = spec.nozzleAt(-40.0);
        assertEquals(-0.28 + 0.8 * Math.sin(Math.toRadians(20.0)), up.y(), 1.0e-9);
        assertEquals(-0.05 - 0.8 * Math.cos(Math.toRadians(-40.0)), down.z(), 1.0e-9);
        assertEquals(4, spec.sensors().size());
        assertEquals(-0.16, spec.sensor(ObstacleSide.FRONT).z(), 1.0e-9);
        assertEquals(0.19, spec.sensor(ObstacleSide.RIGHT).x(), 1.0e-9);
        assertEquals(2, spec.batteryPacks());
        double ix = sim.inertiaX();
        double iy = sim.inertiaY();
        double iz = sim.inertiaZ();
        System.out.printf("WD-4: Masse %.1f kg, Trägheit x %.3f y %.3f z %.3f kg m², Spitzenradius %.3f m%n", sim.mass(), ix, iy, iz, spec.tipRadius());
        assertTrue(ix > 0.2 && ix < 0.8, "Nick-Trägheit unplausibel: " + ix);
        assertTrue(iz > 0.15 && iz < 0.8, "Roll-Trägheit unplausibel: " + iz);
        assertTrue(iy > iz, "Gier-Trägheit kleiner als Roll: " + iy);
        int sum = 0;
        for (RotorSpec rotor : spec.rotors()) {
            sum += rotor.spin();
            assertEquals(0.4475, Math.hypot(rotor.x(), rotor.z()), 1.0e-9);
            assertEquals(0.4875, rotor.y(), 1.0e-9);
            assertTrue(rotor.y() > spec.comHeight(), "Motoren oben, Props über dem Schwerpunkt");
        }
        assertEquals(0, sum, "Drehrichtungen nicht ausgeglichen");
        assertTrue(spec.rotors().get(0).x() > 0.0 && spec.rotors().get(0).z() < 0.0, "Rotor 0 ist vorn rechts");
        assertEquals(1, spec.rotors().get(0).spin());
        for (int i = 0; i < 4; i++) {
            assertEquals(-spec.rotors().get(i).spin(), spec.rotors().get((i + 1) % 4).spin(), "Drehrichtung nicht abwechselnd");
        }
    }

    @Test
    void lanceRecoilActsThroughThePivot() {
        CopterSim sim = airborne(FlightMode.POSITION);
        Vector3d center = sim.pointWorld(FramePoint.CENTER, new Vector3d());
        for (double deg = LanceAngle.MAX_DOWN; deg <= LanceAngle.MAX_UP + 1.0e-9; deg += 10.0) {
            double a = Math.toRadians(deg);
            double fy = -35.0 * Math.sin(a);
            double fz = 35.0 * Math.cos(a);
            Wrench pivot = new Wrench();
            pivot.begin(sim.orientation(), center);
            pivot.addBody(sim.spec().lancePivot(), 0.0, fy, fz);
            Wrench tip = new Wrench();
            tip.begin(sim.orientation(), center);
            tip.addBody(sim.spec().nozzleAt(deg), 0.0, fy, fz);
            assertEquals(tip.torque().x(), pivot.torque().x(), 1.0e-9, "Hebel an Düse und Drehpunkt verschieden bei " + deg);
            assertTrue(pivot.torque().x() < 0.0, "Rückstoß muss die Nase senken bei " + deg + "°: " + pivot.torque().x());
        }
        double ground = LanceAngle.lowest(0.0, sim.spec().lancePivotHeight(), sim.spec().lanceLength());
        double air = LanceAngle.lowest(0.5, sim.spec().lancePivotHeight(), sim.spec().lanceLength());
        double low = LanceAngle.lowest(0.2, sim.spec().lancePivotHeight(), sim.spec().lanceLength());
        System.out.printf("Lanze: am Boden bis %.1f°, in 0,2 m bis %.1f°, in 0,5 m bis %.1f°%n", ground, low, air);
        assertEquals(-10.0, ground, 1.0e-9);
        assertEquals(LanceAngle.MAX_DOWN, air, 1.0e-9);
        assertTrue(low < ground && low > LanceAngle.MAX_DOWN);
        FramePoint nozzle = sim.spec().nozzleAt(ground);
        assertTrue(sim.spec().comHeight() + nozzle.y() >= -1.0e-9, "Düse unter den Füßen: " + (sim.spec().comHeight() + nozzle.y()));
    }

    @Test
    void mixerHandlesFourSingleRotors() {
        CopterSim sim = new CopterSim(CopterSpec.wd4());
        List<RotorSpec> rotors = sim.spec().rotors();
        double[] base = sim.mixFor(0.0, 0.0, 0.0, 0.3);
        double[][] commands = {{0.0, 0.4, 0.0}, {0.4, 0.0, 0.0}, {0.0, 0.0, 0.4}};
        double[][] moments = new double[3][4];
        for (int c = 0; c < commands.length; c++) {
            double[] cmd = sim.mixFor(commands[c][0], commands[c][1], commands[c][2], 0.3);
            for (int i = 0; i < rotors.size(); i++) {
                RotorSpec r = rotors.get(i);
                double d = cmd[i] - base[i];
                moments[c][0] += -r.z() * d;
                moments[c][1] += -r.spin() * d;
                moments[c][2] += r.x() * d;
                moments[c][3] += d;
            }
        }
        System.out.printf("Mischer Gier: Nick %.4f Gier %.4f Roll %.4f Schub %.4f%n", moments[0][0], moments[0][1], moments[0][2], moments[0][3]);
        assertTrue(Math.abs(moments[0][1]) > 0.5, "keine Gier-Autorität");
        assertEquals(0.0, moments[0][0], 1.0e-9);
        assertEquals(0.0, moments[0][2], 1.0e-9);
        assertEquals(0.0, moments[0][3], 1.0e-9);
        assertTrue(Math.abs(moments[1][0]) > 0.1, "keine Nick-Autorität");
        assertEquals(0.0, moments[1][1], 1.0e-9);
        assertEquals(0.0, moments[1][2], 1.0e-9);
        assertTrue(Math.abs(moments[2][2]) > 0.1, "keine Roll-Autorität");
        assertEquals(0.0, moments[2][0], 1.0e-9);
        assertEquals(0.0, moments[2][1], 1.0e-9);
    }

    @Test
    void hoversAtOperatingMass() {
        CopterSim sim = airborne(FlightMode.POSITION);
        double x0 = sim.position().x;
        double z0 = sim.position().z;
        double y0 = sim.position().y;
        double energyStart = sim.energyJoules();
        double share = 0.0;
        double maxDrift = 0.0;
        int ticks = 400;
        for (int i = 0; i < ticks; i++) {
            sim.tick(Controls.HOLD, Environment.AIR, TICK);
            share += sim.thrust() / sim.spec().totalMaxThrust();
            maxDrift = Math.max(maxDrift, Math.hypot(sim.position().x - x0, sim.position().z - z0));
        }
        share /= ticks;
        double power = (energyStart - sim.energyJoules()) / (ticks * TICK);
        double minutes = sim.spec().batteryJoules() / power / 60.0;
        double expected = 8.3 / 16.5;
        System.out.printf("WD-4 8,3 kg: Schub/Höchstschub %.3f (Ziel %.3f), Leistung %.2f kW, Schwebezeit %.1f min, Abweichung %.2f m, Höhe %+.2f m%n",
                share, expected, power / 1000.0, minutes, maxDrift, sim.position().y - y0);
        assertEquals(expected, share, expected * 0.1);
        assertTrue(minutes > 28.0 && minutes < 45.0, "Schwebezeit ohne Schlauch unplausibel: " + minutes);
        assertTrue(maxDrift < 1.0, "Position nicht gehalten: " + maxDrift);
        assertEquals(y0, sim.position().y, 0.3);
        assertTrue(tilt(sim) < 2.0);
    }

    @Test
    void positionModeKeepsTheMatriceLimits() {
        CopterSim sim = airborne(FlightMode.POSITION);
        double maxTilt = 0.0;
        boolean warned = false;
        for (int i = 0; i < 12 / TICK; i++) {
            sim.tick(new Controls(0.0, 1.0, 0.0, 0.5), Environment.AIR, TICK);
            maxTilt = Math.max(maxTilt, tilt(sim));
            warned |= sim.tiltLimited();
        }
        double speed = Math.hypot(sim.velocity().x, sim.velocity().z);
        System.out.printf("P vorwärts nach 12 s: %.2f m/s, Neigung bis %.1f°, z %.1f m%n", speed, maxTilt, sim.position().z);
        assertEquals(10.0, speed, 0.6);
        assertTrue(maxTilt < 30.0, "P weit über 25°: " + maxTilt);
        assertTrue(sim.position().z > 50.0, "nicht nach Süden (Nase bei Gier 0) geflogen: " + sim.position().z);
        for (int i = 0; i < 10 / TICK; i++) {
            sim.tick(Controls.HOLD, Environment.AIR, TICK);
            warned |= sim.tiltLimited();
        }
        assertFalse(warned, "TILT LIMIT beim normalen Beschleunigen oder Bremsen");
        assertTrue(sim.velocity().length() < 0.15, "nicht angehalten: " + sim.velocity().length());
        assertEquals(START_Y, sim.position().y, 0.8);
        run(sim, new Controls(0.0, 0.2, 0.0, 0.5), Environment.AIR, 6.0);
        double slow = Math.hypot(sim.velocity().x, sim.velocity().z);
        System.out.printf("P mit 20 %% Knüppel: %.2f m/s%n", slow);
        assertTrue(slow > 0.3 && slow < 1.0, "Reinigungstempo mit wenig Knüppel: " + slow);
        run(sim, new Controls(0.0, 0.0, 0.0, 1.0), Environment.AIR, 5.0);
        assertEquals(5.0, sim.velocity().y, 0.3);
        run(sim, new Controls(0.0, 0.0, 0.0, 0.0), Environment.AIR, 5.0);
        assertEquals(-4.0, sim.velocity().y, 0.5);
        CopterSim attitude = airborne(FlightMode.ATTITUDE);
        double attTilt = 0.0;
        for (int i = 0; i < 3 / TICK; i++) {
            attitude.tick(new Controls(1.0, 0.0, 0.0, 0.5), Environment.AIR, TICK);
            attTilt = Math.max(attTilt, tilt(attitude));
        }
        System.out.printf("A volle Rolle: Neigung bis %.1f°%n", attTilt);
        assertEquals(31.0, attTilt, 2.0);
    }

    private record StepResult(double maxDrift, double maxTilt, double steadyTilt, double driftAt5, double after3, double maxHeight,
                              double limitShare, boolean limitAtEnd, double awaySpeed) {
    }

    private static StepResult recoil(FlightMode mode, double newton, double rampSeconds, Environment env) {
        return recoil(mode, newton, rampSeconds, env, false);
    }

    private static StepResult recoil(FlightMode mode, double newton, double rampSeconds, Environment env, boolean lanceFixed) {
        return recoil(mode, newton, rampSeconds, env, lanceFixed ? 0.0 : Double.NaN);
    }

    private static StepResult recoil(FlightMode mode, double newton, double rampSeconds, Environment env, double lanceDeg) {
        boolean lanceFixed = !Double.isNaN(lanceDeg);
        double lanceRad = lanceFixed ? Math.toRadians(lanceDeg) : 0.0;
        CopterSim sim = airborne(mode);
        run(sim, Controls.HOLD, env, 4.0);
        double x0 = sim.position().x;
        double z0 = sim.position().z;
        double y0 = sim.position().y;
        PointLoad load = lanceFixed ? PointLoad.body(sim.spec().lancePivot()) : PointLoad.world(sim.spec().lancePivot());
        sim.addLoad(load);
        double maxDrift = 0.0;
        double maxTilt = 0.0;
        double steady = 0.0;
        double driftAt5 = 0.0;
        double after3 = 0.0;
        double maxHeight = 0.0;
        int limited = 0;
        int ticks = (int) Math.round(8.0 / TICK);
        for (int i = 1; i <= ticks; i++) {
            double t = i * TICK;
            double f = rampSeconds > 0.0 ? newton * Math.min(1.0, t / rampSeconds) : newton;
            if (lanceFixed) {
                load.set(0.0, -f * Math.sin(lanceRad), f * Math.cos(lanceRad));
            } else {
                load.set(0.0, 0.0, -f);
            }
            sim.tick(Controls.HOLD, env, TICK);
            double drift = Math.hypot(sim.position().x - x0, sim.position().z - z0);
            maxDrift = Math.max(maxDrift, drift);
            maxTilt = Math.max(maxTilt, tilt(sim));
            maxHeight = Math.max(maxHeight, Math.abs(sim.position().y - y0));
            if (sim.tiltLimited()) {
                limited++;
            }
            if (t >= 3.0 - 1.0e-9) {
                after3 = Math.max(after3, drift);
            }
            if (Math.abs(t - 5.0) < 1.0e-9) {
                driftAt5 = drift;
            }
            if (t >= 6.0 - 1.0e-9) {
                steady = Math.max(steady, tilt(sim));
            }
        }
        double away = -sim.velocity().z;
        StepResult r = new StepResult(maxDrift, maxTilt, steady, driftAt5, after3, maxHeight, limited / (double) ticks, sim.tiltLimited(), away);
        System.out.printf("Rückstoß %.0f N %s %s (Rampe %.1f s, Wind %.0f m/s): größte Abweichung %.2f m, ab 3 s %.2f m, nach 5 s %.2f m, Neigung bis %.1f° (am Ende %.1f°), Höhe ±%.2f m, TILT LIMIT %.0f %% (am Ende %s), weg %.2f m/s%n",
                newton, lanceFixed ? String.format(java.util.Locale.ROOT, "Lanze %+.0f° am Rumpf", lanceDeg) : "waagerecht", mode, rampSeconds, env.windSpeed(), maxDrift, after3, driftAt5, maxTilt, steady, maxHeight, r.limitShare() * 100.0,
                r.limitAtEnd(), away);
        return r;
    }

    @Test
    void foamRecoil17NewtonBarelyMoves() {
        StepResult r = recoil(FlightMode.POSITION, 17.0, 0.0, Environment.AIR);
        assertTrue(r.maxDrift() <= 0.5, "Drift über 0,5 m: " + r.maxDrift());
        assertTrue(r.maxTilt() < 16.0, "Neigung " + r.maxTilt());
        assertFalse(r.limitAtEnd());
    }

    @Test
    void recoil35NewtonIsHeldInPositionMode() {
        StepResult ramp = recoil(FlightMode.POSITION, 35.0, 0.6, Environment.AIR);
        StepResult step = recoil(FlightMode.POSITION, 35.0, 0.0, Environment.AIR);
        assertTrue(ramp.maxDrift() <= 1.0, "Drift über 1 m: " + ramp.maxDrift());
        assertTrue(ramp.steadyTilt() < 25.0, "gehaltene Neigung über 25°: " + ramp.steadyTilt());
        assertTrue(ramp.maxTilt() < 26.5, "Spitze beim Einsetzen: " + ramp.maxTilt());
        assertTrue(ramp.driftAt5() <= 0.3, "nach 5 s nicht zurück: " + ramp.driftAt5());
        assertFalse(ramp.limitAtEnd(), "35 N darf auf Dauer nicht am Neigungslimit stehen");
        assertTrue(step.maxDrift() <= 1.0, "Sprung: Drift über 1 m: " + step.maxDrift());
        assertTrue(step.maxTilt() < 31.5, "Sprung ohne Sanftanlauf: Neigung " + step.maxTilt());
        assertTrue(ramp.maxHeight() < 0.5);
    }

    @Test
    void recoil52NewtonPushesAwayWithTiltWarning() {
        StepResult r = recoil(FlightMode.POSITION, 52.0, 0.6, Environment.AIR);
        assertTrue(r.driftAt5() > 3.0, "52 N wird gehalten, die WD-4 schafft nur etwa 38 N: " + r.driftAt5());
        assertTrue(r.awaySpeed() > 1.0, "nicht weggedrückt: " + r.awaySpeed());
        assertTrue(r.limitAtEnd(), "keine Warnung TILT LIMIT");
        assertTrue(r.steadyTilt() < 26.5, "Neigung über dem Limit, der Rückstoß-Hebel kippt die Drohne: " + r.steadyTilt());
        assertTrue(r.maxHeight() < 0.8, "Höhe nicht gehalten: " + r.maxHeight());
    }

    @Test
    void recoil82NewtonAtFullPumpOverpowersThePitchAuthority() {
        CopterSpec spec = CopterSpec.wd4();
        double authority = 0.0;
        for (RotorSpec rotor : spec.rotors()) {
            authority += 0.5 * spec.rotorMaxThrust() * Math.abs(rotor.z());
        }
        double moment = -spec.lancePivot().y() * 82.0;
        double normal = -spec.lancePivot().y() * 31.5;
        StepResult r = recoil(FlightMode.POSITION, 82.0, 0.6, Environment.AIR);
        System.out.printf("Nickmoment der Lanze: NORMAL 31,5 N %.1f Nm, HOCH 82 N %.1f Nm, Nick-Autorität %.1f Nm (%.0f %%)%n", normal, moment, authority,
                moment / authority * 100.0);
        assertTrue(normal < 0.4 * authority, "Standarddruck zu nah an der Nick-Autorität");
        assertTrue(moment > 0.85 * authority, "82 N sollte die WD-4 an die Grenze der Nick-Autorität bringen");
        assertTrue(r.limitShare() > 0.5, "keine Warnung TILT LIMIT bei 82 N");
        StringBuilder sweep = new StringBuilder("Fluglage bei Rückstoß (Rampe 0,6 s, 8 s): ");
        double upsetLevel = Double.NaN;
        double upsetFixed = Double.NaN;
        for (double f = 50.0; f <= 82.0 + 1.0e-9; f += 4.0) {
            StepResult level = recoil(FlightMode.POSITION, f, 0.6, Environment.AIR, false);
            StepResult fixed = recoil(FlightMode.POSITION, f, 0.6, Environment.AIR, true);
            sweep.append(String.format(java.util.Locale.ROOT, "%.0f N: waagerecht %.0f°/±%.1f m, Lanze 0° %.0f°/±%.1f m; ", f, level.maxTilt(), level.maxHeight(),
                    fixed.maxTilt(), fixed.maxHeight()));
            if (Double.isNaN(upsetLevel) && level.maxTilt() > 45.0) {
                upsetLevel = f;
            }
            if (Double.isNaN(upsetFixed) && fixed.maxTilt() > 45.0) {
                upsetFixed = f;
            }
        }
        System.out.println(sweep);
        System.out.printf("Fluglage verloren ab: waagerecht %.0f N, Lanze 0° am Rumpf %.0f N%n", upsetLevel, upsetFixed);
        assertTrue(!(upsetLevel <= 52.0) && !(upsetFixed <= 52.0), "NORMAL mit vollem Druck darf die WD-4 nicht kippen");
    }

    @Test
    void attitudeModeDrifts() {
        StepResult r = recoil(FlightMode.ATTITUDE, 35.0, 0.6, Environment.AIR);
        assertTrue(r.driftAt5() > 3.0, "Modus A driftet nicht: " + r.driftAt5());
        assertTrue(r.maxTilt() < 15.0, "Modus A nicht selbstnivellierend: " + r.maxTilt());
        assertTrue(r.maxHeight() < 0.5, "Höhe nicht gehalten: " + r.maxHeight());
        assertFalse(r.limitAtEnd(), "TILT LIMIT gilt nur im Modus P");
    }

    private record WindHold(double maxDrift, double maxTilt, double peakRecoil, double limitShare) {
    }

    private static WindHold sprayInWindAwayFromTheWall(SprayMode mode, int pumpBar, long seed) {
        return sprayInWindAwayFromTheWall(mode, pumpBar, seed, 10.0);
    }

    private static WindHold sprayInWindAwayFromTheWall(SprayMode mode, int pumpBar, long seed, double height) {
        WaterPhysics.Flow target = WaterPhysics.solve(mode, pumpBar, height, WashdownRules.HOSE_LENGTH_DEFAULT);
        CopterSim sim = new CopterSim(CopterSpec.wd4(), seed);
        sim.resetLevel(0.0);
        sim.setPosition(0.0, START_Y, 0.0);
        assertTrue(sim.arm(true));
        for (int i = 0; i < sim.rotorCount(); i++) {
            sim.setRotorSpeed(i, 0.49);
        }
        assertTrue(sim.setMode(FlightMode.POSITION));
        Vector3d away = sim.orientation().transform(new Vector3d(0.0, 0.0, 1.0));
        away.y = 0.0;
        away.normalize();
        Environment wind = Environment.AIR.withWind(away.x * WashdownRules.WIND_DEFAULT, away.z * WashdownRules.WIND_DEFAULT);
        run(sim, Controls.HOLD, wind, 10.0);
        double x0 = sim.position().x;
        double z0 = sim.position().z;
        PointLoad load = PointLoad.body(sim.spec().lancePivot());
        sim.addLoad(load);
        SprayValve valve = new SprayValve();
        double maxDrift = 0.0;
        double maxTilt = 0.0;
        double peak = 0.0;
        int limited = 0;
        int ticks = (int) Math.round(12.0 / TICK);
        for (int i = 0; i < ticks; i++) {
            valve.update(mode, target, true, true, Nozzle.ROTOR.axialShare(), TICK);
            double f = valve.recoil();
            double a = Math.toRadians(0.0);
            load.set(0.0, -f * Math.sin(a), f * Math.cos(a));
            sim.tick(Controls.HOLD, wind, TICK);
            maxDrift = Math.max(maxDrift, Math.hypot(sim.position().x - x0, sim.position().z - z0));
            maxTilt = Math.max(maxTilt, tilt(sim));
            peak = Math.max(peak, f);
            if (sim.tiltLimited()) {
                limited++;
            }
        }
        return new WindHold(maxDrift, maxTilt, peak, limited / (double) ticks);
    }

    @Test
    void normalHoldsWithLanceLevelInStandardWindAwayFromTheWall() {
        double worst = 0.0;
        double tilt = 0.0;
        double share = 0.0;
        double recoil = 0.0;
        double highWorst = 0.0;
        double highRecoil = 0.0;
        double highShare = 0.0;
        double groundWorst = 0.0;
        double groundRecoil = 0.0;
        for (long seed = 1L; seed <= 5L; seed++) {
            WindHold r = sprayInWindAwayFromTheWall(SprayMode.RINSE, WaterPhysics.PUMP_DEFAULT, seed);
            WindHold low = sprayInWindAwayFromTheWall(SprayMode.RINSE, WaterPhysics.PUMP_DEFAULT, seed, 0.0);
            groundWorst = Math.max(groundWorst, low.maxDrift());
            groundRecoil = low.peakRecoil();
            worst = Math.max(worst, r.maxDrift());
            tilt = Math.max(tilt, r.maxTilt());
            share = Math.max(share, r.limitShare());
            recoil = r.peakRecoil();
            WindHold high = sprayInWindAwayFromTheWall(SprayMode.HIGH, WaterPhysics.PUMP_DEFAULT, seed);
            highWorst = Math.max(highWorst, high.maxDrift());
            highShare = Math.max(highShare, high.limitShare());
            highRecoil = high.peakRecoil();
        }
        System.out.printf(java.util.Locale.ROOT, "[Lanze 0° Standardwind] Pumpe %d bar: NORMAL %.1f N, Drift bis %.2f m (5 Seeds), Neigung bis %.1f°, TILT LIMIT bis %.0f %%; HOCH %.1f N, Drift bis %.2f m, TILT LIMIT bis %.0f %%%n",
                WaterPhysics.PUMP_DEFAULT, recoil, worst, tilt, share * 100.0, highRecoil, highWorst, highShare * 100.0);
        System.out.printf(java.util.Locale.ROOT, "[Lanze 0° Standardwind] Pumpe %d bar, Düse auf Pumpenhöhe: NORMAL %.1f N, Drift bis %.2f m%n",
                WaterPhysics.PUMP_DEFAULT, groundRecoil, groundWorst);
        assertTrue(worst <= 1.0, "Lanze 0°, Standardwind von der Wand weg, NORMAL mit Standarddruck: Drift " + worst);
        assertTrue(groundWorst <= 1.0, "dasselbe auf Pumpenhöhe: Drift " + groundWorst);
    }

    private static int crashesUnderRecoil(double newton) {
        CopterSim sim = airborne(FlightMode.POSITION);
        run(sim, Controls.HOLD, Environment.AIR, 4.0);
        PointLoad load = PointLoad.body(sim.spec().lancePivot());
        sim.addLoad(load);
        JobStats stats = new JobStats();
        int ticks = (int) Math.round(8.0 / TICK);
        for (int i = 1; i <= ticks; i++) {
            load.set(0.0, 0.0, newton * Math.min(1.0, i * TICK / 0.6));
            sim.tick(Controls.HOLD, Environment.AIR, TICK);
            stats.tick(false);
            stats.tilt(tilt(sim));
        }
        return stats.summary(0.0).crashes();
    }

    @Test
    void overPressureUpsetCountsAsACrash() {
        int normal = crashesUnderRecoil(27.5);
        int high = crashesUnderRecoil(34.2);
        int edge = crashesUnderRecoil(58.0);
        int upset = crashesUnderRecoil(66.0);
        int full = crashesUnderRecoil(82.0);
        System.out.printf("Abstürze durch Kippen (Lanze 0°, 8 s): 27,5 N %d, 34,2 N %d, 58 N %d, 66 N %d, 82 N %d%n", normal, high, edge, upset, full);
        assertEquals(0, normal + high + edge, "haltbare Rückstöße dürfen nicht als Absturz zählen");
        assertTrue(upset >= 1 && full >= 1, "Kippen durch Überdruck muss als Absturz zählen");
    }

    @Test
    void defaultNormalKeepsAReserveWithTheLanceLevel() {
        WaterPhysics.Flow flow = WaterPhysics.solve(SprayMode.RINSE, WaterPhysics.PUMP_DEFAULT, 10.0, 30.0);
        WaterPhysics.Flow highFlow = WaterPhysics.solve(SprayMode.HIGH, WaterPhysics.PUMP_DEFAULT, 10.0, 30.0);
        double newton = WaterPhysics.recoil(flow.litersPerMinute(), flow.bar()) * Nozzle.ROTOR.axialShare();
        double high = WaterPhysics.recoil(highFlow.litersPerMinute(), highFlow.bar()) * Nozzle.ROTOR.axialShare();
        double weight = 8.3 * CopterSpec.GRAVITY;
        double level = weight * Math.tan(Math.toRadians(25.0));
        double fixed = weight * Math.sin(Math.toRadians(25.0));
        System.out.printf("Pumpe %d bar, 10 m hoch, 30 m Schlauch: NORMAL %.1f bar %.1f l/min %.1f N (%.0f %% der Grenze), HOCH %.1f N (%.0f %%); halten bei 25°: waagerechter Strahl %.1f N, Lanze 0° am Rumpf %.1f N%n",
                WaterPhysics.PUMP_DEFAULT, flow.bar(), flow.litersPerMinute(), newton, 100.0 * newton / fixed, high, 100.0 * high / fixed, level, fixed);
        assertTrue(newton >= 27.0 && newton <= 28.0, "NORMAL mit Standarddruck soll bei etwa 80 % der Grenze liegen: " + newton);
        assertTrue(newton <= 0.82 * fixed, "NORMAL ohne Reserve: " + newton + " von " + fixed);
        assertTrue(high > newton, "HOCH unter NORMAL");
        StepResult calm = recoil(FlightMode.POSITION, newton, 0.6, Environment.AIR, true);
        assertTrue(calm.maxDrift() <= 1.0, "NORMAL nicht haltbar: " + calm.maxDrift());
        assertFalse(calm.limitAtEnd(), "NORMAL steht auf Dauer am Neigungslimit");
        StepResult raised = recoil(FlightMode.POSITION, newton, 0.6, Environment.AIR.withWind(0.0, -3.0), 20.0);
        assertTrue(raised.maxDrift() <= 1.0 && raised.limitShare() < 0.5, "Lanze hoch hält NORMAL bei Standardwind nicht: " + raised.maxDrift());
    }

    private static RayCaster planeZ(double wallZ) {
        return (from, dir, max) -> {
            if (dir.z() <= 1.0e-9) {
                return max;
            }
            double t = (wallZ - from.z()) / dir.z();
            return t >= 0.0 && t < max ? t : max;
        };
    }

    private static RayCaster planeX(double wallX) {
        return (from, dir, max) -> {
            if (dir.x() >= -1.0e-9) {
                return max;
            }
            double t = (wallX - from.x()) / dir.x();
            return t >= 0.0 && t < max ? t : max;
        };
    }

    private static RayCaster floor(double floorY) {
        return (from, dir, max) -> {
            if (dir.y() >= -1.0e-9) {
                return max;
            }
            double t = (floorY - from.y()) / dir.y();
            return t >= 0.0 && t < max ? t : max;
        };
    }

    private static Environment sense(CopterSim sim, RayCaster caster, double floorY) {
        Vector3d f = sim.forwardHorizontal(new Vector3d());
        Clearance clear = Clearance.NONE;
        for (ObstacleSide side : ObstacleSide.values()) {
            double dx = side.bodyX() * -f.z - side.bodyZ() * f.x;
            double dz = side.bodyX() * f.x - side.bodyZ() * f.z;
            Vector3d origin = sim.pointWorld(sim.spec().sensor(side), new Vector3d());
            clear = clear.with(side, SensorCone.scan(caster, origin, dx, dz, origin.y - floorY));
        }
        return Environment.AIR.withClearance(clear);
    }

    private static RayCaster planeZBack(double wallZ) {
        return (from, dir, max) -> {
            if (dir.z() >= -1.0e-9) {
                return max;
            }
            double t = (wallZ - from.z()) / dir.z();
            return t >= 0.0 && t < max ? t : max;
        };
    }

    private static RayCaster planeXRight(double wallX) {
        return (from, dir, max) -> {
            if (dir.x() <= 1.0e-9) {
                return max;
            }
            double t = (wallX - from.x()) / dir.x();
            return t >= 0.0 && t < max ? t : max;
        };
    }

    private static double approach(CopterSim sim, Controls stick, RayCaster wall, double seconds, java.util.function.ToDoubleFunction<CopterSim> gap) {
        double closest = Double.POSITIVE_INFINITY;
        for (int i = 0; i < seconds / TICK; i++) {
            sim.tick(stick, sense(sim, wall, Double.NEGATIVE_INFINITY), TICK);
            closest = Math.min(closest, gap.applyAsDouble(sim));
        }
        return closest;
    }

    @Test
    void sensorsIgnoreFlatGroundAtLowHeight() {
        CopterSim sim = airborne(FlightMode.POSITION);
        double floorY = sim.position().y - 0.5;
        RayCaster ground = floor(floorY);
        double seen = Double.POSITIVE_INFINITY;
        for (int i = 0; i < 6 / TICK; i++) {
            Environment env = sense(sim, ground, floorY).withGround(sim.position().y - floorY, false);
            seen = Math.min(seen, env.clearance().min());
            sim.tick(new Controls(0.0, 1.0, 0.0, 0.5), env, TICK);
        }
        double speed = Math.hypot(sim.velocity().x, sim.velocity().z);
        Vector3d origin = sim.pointWorld(sim.spec().sensor(ObstacleSide.FRONT), new Vector3d());
        double raw = SensorCone.scan(ground, origin, 0.0, 1.0, Double.POSITIVE_INFINITY);
        System.out.printf("Sensoren über flachem Boden in 0,5 m: gemessen %.1f m (ohne Bodenfilter %.2f m), Tempo %.2f m/s%n", seen, raw, speed);
        assertTrue(raw < 5.0, "Testboden wird nicht getroffen");
        assertFalse(Double.isFinite(seen), "Sensoren halten den Boden für eine Wand: " + seen);
        assertTrue(speed > 8.0, "bremst über flachem Boden: " + speed);
    }

    @Test
    void obstacleSensingBrakesOnAllFourSides() {
        double brake = Environment.BRAKE_DEFAULT;
        CopterSim front = airborne(FlightMode.POSITION);
        double wallZ = front.position().z + 40.0;
        double frontGap = approach(front, new Controls(0.0, 1.0, 0.0, 0.5), planeZ(wallZ), 16.0,
                sim -> wallZ - sim.pointWorld(sim.spec().sensor(ObstacleSide.FRONT), new Vector3d()).z);
        boolean braking = front.obstacleBraking() && front.nav().brakeSide() == ObstacleSide.FRONT;
        double rest = front.velocity().length();
        CopterSim right = airborne(FlightMode.POSITION);
        double wallX = right.position().x - 25.0;
        double rightGap = approach(right, new Controls(1.0, 0.0, 0.0, 0.5), planeX(wallX), 14.0,
                sim -> sim.pointWorld(sim.spec().sensor(ObstacleSide.RIGHT), new Vector3d()).x - wallX);
        CopterSim left = airborne(FlightMode.POSITION);
        double wallLeft = left.position().x + 12.0;
        double leftGap = approach(left, new Controls(-0.5, 0.0, 0.0, 0.5), planeXRight(wallLeft), 12.0,
                sim -> wallLeft - sim.pointWorld(sim.spec().sensor(ObstacleSide.LEFT), new Vector3d()).x);
        CopterSim back = airborne(FlightMode.POSITION);
        double wallBack = back.position().z - 12.0;
        double backGap = approach(back, new Controls(0.0, -0.5, 0.0, 0.5), planeZBack(wallBack), 12.0,
                sim -> sim.pointWorld(sim.spec().sensor(ObstacleSide.BACK), new Vector3d()).z - wallBack);
        System.out.printf("Hinderniserkennung (Bremsabstand %.1f m): vorn aus 10 m/s %.2f m (Rest %.2f m/s, BRAKE %s), seitlich aus 10 m/s %.2f m, links %.2f m, hinten %.2f m%n",
                brake, frontGap, rest, braking, rightGap, leftGap, backGap);
        for (double gap : new double[]{frontGap, rightGap, leftGap, backGap}) {
            assertTrue(gap >= brake, "näher als der Bremsabstand: " + gap);
            assertTrue(gap < brake + 1.0, "bremst zu früh: " + gap);
        }
        assertTrue(rest < 0.15);
        assertTrue(braking, "BRAKE F fehlt");
        CopterSim far = airborne(FlightMode.POSITION);
        double farWall = far.position().z + 12.0;
        double farGap = approach(far, new Controls(0.0, 0.5, 0.0, 0.5), planeZ(farWall), 10.0,
                sim -> farWall - sim.pointWorld(sim.spec().sensor(ObstacleSide.FRONT), new Vector3d()).z);
        CopterSim six = airborne(FlightMode.POSITION);
        double sixWall = six.position().z + 15.0;
        double sixGap = Double.POSITIVE_INFINITY;
        for (int i = 0; i < 10 / TICK; i++) {
            six.tick(new Controls(0.0, 0.5, 0.0, 0.5), sense(six, planeZ(sixWall), Double.NEGATIVE_INFINITY).withBrakeDistance(6.0), TICK);
            sixGap = Math.min(sixGap, sixWall - six.pointWorld(six.spec().sensor(ObstacleSide.FRONT), new Vector3d()).z);
        }
        far.setSensorsEnabled(false);
        run(far, new Controls(0.0, 0.5, 0.0, 0.5), sense(far, planeZ(farWall), Double.NEGATIVE_INFINITY), 2.0);
        double without = farWall - far.pointWorld(far.spec().sensor(ObstacleSide.FRONT), new Vector3d()).z;
        System.out.printf("Regel brake_distance 6 m: %.2f m; Schalter aus: %.2f m statt %.2f m%n", sixGap, without, farGap);
        assertTrue(sixGap >= 6.0 && sixGap < 7.0, "Regel Bremsabstand wirkt nicht: " + sixGap);
        assertTrue(without < farGap - 1.0, "Schalter aus wirkt nicht: " + without);
        CopterSim attitude = airborne(FlightMode.ATTITUDE);
        double attWall = attitude.position().z + 8.0;
        double attGap = approach(attitude, new Controls(0.0, 0.3, 0.0, 0.5), planeZ(attWall), 6.0,
                sim -> attWall - sim.pointWorld(sim.spec().sensor(ObstacleSide.FRONT), new Vector3d()).z);
        System.out.printf("Modus A: Hinderniserkennung bremst nicht, Abstand %.2f m%n", attGap);
        assertTrue(attGap < brake, "Modus A bremst: " + attGap);
    }

    @Test
    void sprayMistFalseAlarmBlocksForwardFlight() {
        CopterSim sim = airborne(FlightMode.POSITION);
        assertTrue(sim.sensorFalseAlarm(1.5));
        double z0 = sim.position().z;
        run(sim, new Controls(0.0, 1.0, 0.0, 0.5), Environment.AIR, 1.4);
        double during = sim.position().z - z0;
        assertTrue(sim.falseAlarmActive());
        run(sim, new Controls(0.0, 1.0, 0.0, 0.5), Environment.AIR, 3.0);
        double after = sim.position().z - z0;
        System.out.printf("Fehlalarm: vorwärts %.2f m währenddessen, %.2f m danach%n", during, after);
        assertTrue(during < 0.3, "Fehlalarm bremst nicht: " + during);
        assertTrue(after > 2.0, "nach dem Fehlalarm geht es nicht weiter: " + after);
        sim.setSensorsEnabled(false);
        assertFalse(sim.sensorFalseAlarm(1.0));
    }

    @Test
    void gpsLossForcesAttitudeUntilStableAndPilotSwitches() {
        CopterSim sim = airborne(FlightMode.POSITION);
        double clear = sim.gps().sigma();
        run(sim, Controls.HOLD, Environment.AIR.withSky(0.5), 4.0);
        double shaded = sim.gps().sigma();
        assertTrue(shaded > clear * 1.5, "Abschattung vergrößert den Fehler nicht: " + clear + " -> " + shaded);
        assertEquals(FlightMode.POSITION, sim.mode());
        run(sim, Controls.HOLD, Environment.AIR.withSky(0.05), 3.0);
        assertTrue(sim.gps().lost());
        assertEquals(FlightMode.ATTITUDE, sim.mode());
        assertTrue(sim.gpsForcedAttitude());
        assertFalse(sim.setMode(FlightMode.POSITION));
        run(sim, Controls.HOLD, Environment.AIR, 1.5);
        assertFalse(sim.setMode(FlightMode.POSITION), "GPS zu früh zurück");
        run(sim, Controls.HOLD, Environment.AIR, 4.0);
        assertFalse(sim.gps().lost());
        assertEquals(FlightMode.ATTITUDE, sim.mode(), "schaltet ohne Pilot zurück");
        assertTrue(sim.setMode(FlightMode.POSITION));
        assertFalse(sim.gpsForcedAttitude());
        assertEquals(START_Y, sim.position().y, 1.0);
    }

    @Test
    void yawsWithFourRotors() {
        CopterSim sim = airborne(FlightMode.POSITION);
        double h0 = heading(sim);
        double x0 = sim.position().x;
        double z0 = sim.position().z;
        double maxTilt = 0.0;
        for (int i = 0; i < 3.0 / TICK; i++) {
            sim.tick(new Controls(0.0, 0.0, 1.0, 0.5), Environment.AIR, TICK);
            maxTilt = Math.max(maxTilt, tilt(sim));
        }
        double rate = Math.toDegrees(Math.abs(sim.omega().y));
        double turned = Math.abs(Math.IEEEremainder(heading(sim) - h0, 360.0));
        System.out.printf("Gier: %.0f°/s, %.0f° in 3 s, Neigung bis %.1f°, Versatz %.2f m%n", rate, turned, maxTilt,
                Math.hypot(sim.position().x - x0, sim.position().z - z0));
        assertEquals(60.0, rate, 8.0);
        assertTrue(turned > 120.0, "zu wenig gedreht: " + turned);
        assertTrue(maxTilt < 3.0, "Gieren kippt die Drohne: " + maxTilt);
        assertEquals(START_Y, sim.position().y, 0.3);
        assertTrue(Math.hypot(sim.position().x - x0, sim.position().z - z0) < 0.5);
    }

    @Test
    void gustsMoveThePositionAboutAMeter() {
        CopterSim sim = airborne(FlightMode.POSITION);
        Environment wind = Environment.AIR.withWind(6.0, 0.0);
        run(sim, Controls.HOLD, wind, 30.0);
        double x0 = sim.nav().holdX();
        double z0 = sim.nav().holdZ();
        double max = 0.0;
        for (int i = 0; i < 90 / TICK; i++) {
            sim.tick(Controls.HOLD, wind, TICK);
            max = Math.max(max, Math.hypot(sim.position().x - x0, sim.position().z - z0));
        }
        System.out.printf("Wind 6 m/s mit Böen: Abweichung bis %.2f m, Neigung %.1f°%n", max, tilt(sim));
        assertTrue(max > 0.2 && max < 1.8, "Abweichung in Böen unplausibel: " + max);
    }

    @Test
    void wallEffectPullsTowardTheWall() {
        CopterSim manual = airborne(FlightMode.ATTITUDE);
        Environment near = Environment.AIR.withWall(0.6, -1.0, 0.0);
        double x0 = manual.position().x;
        run(manual, Controls.HOLD, near, 3.0);
        double pulled = x0 - manual.position().x;
        CopterSim hold = airborne(FlightMode.POSITION);
        double hx = hold.position().x;
        double hz = hold.position().z;
        double unrest = 0.0;
        for (int i = 0; i < 4 / TICK; i++) {
            hold.tick(Controls.HOLD, near, TICK);
            unrest = Math.max(unrest, hold.omega().length());
        }
        double held = Math.hypot(hold.position().x - hx, hold.position().z - hz);
        CopterSim calm = airborne(FlightMode.POSITION);
        double quiet = 0.0;
        for (int i = 0; i < 4 / TICK; i++) {
            calm.tick(Controls.HOLD, Environment.AIR, TICK);
            quiet = Math.max(quiet, calm.omega().length());
        }
        System.out.printf("Wandeffekt 0,6 m: Modus A %.2f m zur Wand, Position %.2f m, Unruhe %.3f statt %.3f rad/s%n", pulled, held, unrest, quiet);
        assertTrue(pulled > 0.15, "kein Sog zur Wand: " + pulled);
        assertTrue(held < 0.6, "Modus P hält nicht: " + held);
        assertTrue(unrest > quiet * 2.0, "keine Unruhe an der Wand");
    }

    @Test
    void groundEffectBelowThreeMeters() {
        CopterSim high = airborne(FlightMode.POSITION);
        CopterSim low = airborne(FlightMode.POSITION);
        Environment highEnv = Environment.ground(10.0, false);
        Environment lowEnv = Environment.ground(0.9, false);
        run(high, Controls.HOLD, highEnv, 4.0);
        run(low, Controls.HOLD, lowEnv, 4.0);
        double highThrottle = 0.0;
        double lowThrottle = 0.0;
        double highUnrest = 0.0;
        double lowUnrest = 0.0;
        for (int i = 0; i < 4 / TICK; i++) {
            high.tick(Controls.HOLD, highEnv, TICK);
            low.tick(Controls.HOLD, lowEnv, TICK);
            highThrottle += high.throttleOutput();
            lowThrottle += low.throttleOutput();
            highUnrest = Math.max(highUnrest, high.omega().length());
            lowUnrest = Math.max(lowUnrest, low.omega().length());
        }
        System.out.printf("Bodeneffekt: Gas %.3f in 0,9 m statt %.3f in 10 m, Unruhe %.3f statt %.3f rad/s%n", lowThrottle * TICK / 4.0,
                highThrottle * TICK / 4.0, lowUnrest, highUnrest);
        assertTrue(lowThrottle < highThrottle * 0.99, "kein Auftriebsgewinn in Bodennähe");
        assertTrue(lowUnrest > highUnrest * 2.0, "keine Unruhe in Bodennähe");
    }

    @Test
    void wrenchUsesTheFramePoint() {
        CopterSim sim = airborne(FlightMode.POSITION);
        Wrench w = new Wrench();
        Vector3d center = sim.pointWorld(FramePoint.CENTER, new Vector3d());
        w.begin(sim.orientation(), center);
        w.addBody(sim.spec().nozzle(), 0.0, 0.0, 35.0);
        assertEquals(-0.28 * 35.0, w.torque().x(), 1.0e-6);
        assertEquals(0.0, w.torque().y(), 1.0e-6);
        assertEquals(0.0, w.torque().z(), 1.0e-6);
        Vector3d force = new Vector3d(w.force());
        Vector3d torque = new Vector3d(w.torque());
        Vector3d nozzle = sim.pointWorld(sim.spec().nozzle(), new Vector3d());
        w.begin(sim.orientation(), center);
        w.addWorldAt(nozzle, force.x, force.y, force.z);
        assertEquals(torque.x, w.torque().x(), 1.0e-6);
        assertEquals(torque.z, w.torque().z(), 1.0e-6);
    }

    @Test
    void landsAndDisarmsInBothModes() {
        for (FlightMode mode : FlightMode.values()) {
            CopterSim sim = new CopterSim(CopterSpec.wd4());
            sim.resetLevel(0.0);
            sim.setPosition(0.0, 64.0, 0.0);
            assertTrue(sim.arm(true));
            assertTrue(sim.setMode(mode));
            double y = 64.0;
            for (int i = 0; i < 35 * 20; i++) {
                double ground = y - 64.0;
                boolean onGround = ground < 0.01;
                Controls c = i < 100 ? new Controls(0, 0, 0, 1.0) : i < 160 ? Controls.HOLD : new Controls(0, 0, 0, 0.0);
                sim.tick(c, Environment.ground(ground, onGround), TICK);
                Vector3d d = sim.displacement();
                double ny = Math.max(64.0, y + d.y);
                Vector3d actual = new Vector3d(d.x, ny - y, d.z);
                sim.resolveCollision(actual, TICK);
                y = ny;
                sim.setPosition(sim.position().x, y, sim.position().z);
            }
            System.out.printf("Nach Landung (%s): Höhe %.2f, scharf %s%n", mode, y - 64.0, sim.armed());
            assertEquals(64.0, y, 0.05);
            assertFalse(sim.armed(), mode + ": nach Landung nicht entschärft");
        }
    }
}
