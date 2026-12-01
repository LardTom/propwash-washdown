package de.lardtom.washdown.dirt;

import de.lardtom.washdown.sim.water.AirField;
import de.lardtom.washdown.sim.water.JetSim;
import de.lardtom.washdown.sim.water.Nozzle;
import de.lardtom.washdown.sim.water.SprayMode;
import de.lardtom.washdown.sim.water.WaterPhysics;
import de.lardtom.washdown.water.JetHit;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CleaningTest {
    private static final int TPS = 20;
    private static final int HITS_PER_TICK = 8;
    private static final CleaningSpeed REFERENCE = CleaningSpeed.reference();
    private static final int DWELL_TICKS = REFERENCE.dwellTicks();
    private static final BlockPos TARGET = new BlockPos(2, 66, 0);
    private static final Vec3 AIM = new Vec3(2.5, 66.5, 1.0);

    enum Mode {
        FOAM(15.0, 25.0, true),
        NORMAL(21.0, 120.0, false),
        HIGH(30.0, 150.0, false);

        final double litresPerMinute;
        final double bar;
        final boolean foam;

        Mode(double litresPerMinute, double bar, boolean foam) {
            this.litresPerMinute = litresPerMinute;
            this.bar = bar;
            this.foam = foam;
        }
    }

    private static final class Rig {
        final TestSurface surface = new TestSurface().wall(0, 4, 64, 68, 0);
        final DirtMap map = new DirtMap();
        long now = 1000L;
        long sweep;
        boolean runoff = false;
        CleaningSpeed speed = REFERENCE;

        Rig at(CleaningSpeed value) {
            this.speed = value;
            return this;
        }

        Rig dirty(DirtKind kind) {
            DirtFace face = this.map.getOrCreate(TARGET, Direction.SOUTH);
            for (int i = 0; i < DirtFace.CELLS; i++) {
                face.set(i, kind, DirtFace.MAX_AMOUNT);
            }
            this.map.changed(TARGET, Direction.SOUTH);
            return this;
        }

        int left() {
            DirtFace face = this.map.get(TARGET, Direction.SOUTH);
            return face == null ? 0 : face.total();
        }

        int foam() {
            DirtFace face = this.map.get(TARGET, Direction.SOUTH);
            return face == null ? 0 : face.foam();
        }

        void spray(Mode mode, double wallBar, int ticks) {
            this.spray(mode.litresPerMinute, wallBar, mode.foam, ticks);
        }

        void spray(double litresPerMinute, double wallBar, boolean foam, int ticks) {
            double perHit = litresPerMinute / 60.0 / TPS / HITS_PER_TICK;
            for (int t = 0; t < ticks; t++) {
                List<JetHit> hits = new ArrayList<>();
                for (int h = 0; h < HITS_PER_TICK; h++) {
                    long n = this.sweep++;
                    double u = 0.12 + 0.76 * frac(0.5 + n * 0.7548776662466927);
                    double v = 0.12 + 0.76 * frac(0.5 + n * 0.5698402909980532);
                    Vec3 p = new Vec3(TARGET.getX() + u, TARGET.getY() + v, AIM.z);
                    hits.add(new JetHit(TARGET, Direction.SOUTH, p, 0.18, perHit, wallBar, -0.98, foam));
                }
                DirtCleaner.apply(this.map, this.surface, hits, this.now, this.speed, this.runoff);
                this.now++;
            }
        }

        int ticksToClean(Mode mode, double wallBar, int limit) {
            for (int t = 1; t <= limit; t++) {
                this.spray(mode, wallBar, 1);
                if (this.left() == 0) {
                    return t;
                }
            }
            return Integer.MAX_VALUE;
        }

        int ticksToClean(Wd4Jet jet, int limit) {
            for (int t = 1; t <= limit; t++) {
                this.spray(jet.litresPerMinute(), jet.wallBar(), jet.foam(), 1);
                if (this.left() == 0) {
                    return t;
                }
            }
            return Integer.MAX_VALUE;
        }

        int ticksToFoam(Wd4Jet jet, int limit) {
            for (int t = 1; t <= limit; t++) {
                this.spray(jet.litresPerMinute(), jet.wallBar(), true, 1);
                if (this.foam() == DirtFace.MAX_FOAM) {
                    return t;
                }
            }
            return Integer.MAX_VALUE;
        }

        void foamAndWait(int foamTicks, int waitTicks) {
            this.spray(Mode.FOAM, Mode.FOAM.bar, foamTicks);
            this.now += waitTicks;
        }
    }

    private static double frac(double x) {
        return x - Math.floor(x);
    }

    private static String seconds(int ticks) {
        return ticks == Integer.MAX_VALUE ? "nie" : String.format(Locale.ROOT, "%.2f s", ticks / (double) TPS);
    }

    @Test
    void dirtGoesWithAnyWater() {
        int normal = new Rig().dirty(DirtKind.DIRT).ticksToClean(Mode.NORMAL, 120.0, 20 * TPS);
        int foamWater = new Rig().dirty(DirtKind.DIRT).ticksToClean(Mode.FOAM, 25.0, 30 * TPS);
        System.out.println("[Schmutz] NORMAL 120 bar " + seconds(normal) + ", Schaumwasser 25 bar " + seconds(foamWater));
        assertTrue(normal >= TPS / 4 && normal <= 4 * TPS, "Schmutz NORMAL in Sekunden: " + seconds(normal));
        assertTrue(foamWater <= 10 * TPS, "Schmutz geht auch mit Schaumwasser: " + seconds(foamWater));
    }

    @Test
    void sootNeedsMuchWater() {
        int dirt = new Rig().dirty(DirtKind.DIRT).ticksToClean(Mode.NORMAL, 120.0, 30 * TPS);
        int soot = new Rig().dirty(DirtKind.SOOT).ticksToClean(Mode.NORMAL, 120.0, 60 * TPS);
        int sootHigh = new Rig().dirty(DirtKind.SOOT).ticksToClean(Mode.HIGH, 150.0, 60 * TPS);
        System.out.println("[Ruß] NORMAL " + seconds(soot) + ", HOCH " + seconds(sootHigh) + ", Schmutz " + seconds(dirt));
        assertTrue(soot >= 3 * dirt, "Ruß braucht mehr Wasser als Schmutz");
        assertTrue(soot <= 15 * TPS, "Ruß geht in Sekunden weg: " + seconds(soot));
        assertTrue(sootHigh < soot, "mehr Durchfluss hilft bei Ruß");
    }

    @Test
    void mossNeedsPressure() {
        int strong = new Rig().dirty(DirtKind.MOSS).ticksToClean(Mode.NORMAL, 45.0, 30 * TPS);
        int edge = new Rig().dirty(DirtKind.MOSS).ticksToClean(Mode.NORMAL, 27.0, 120 * TPS);
        Rig weak = new Rig().dirty(DirtKind.MOSS);
        weak.spray(Mode.NORMAL, 18.0, 20 * TPS);
        int start = 16 * DirtFace.MAX_AMOUNT;
        System.out.println("[Moos] WD-4 in 2,5 m (45 bar an der Wand) " + seconds(strong) + ", 27 bar " + seconds(edge) + ", 18 bar nach 20 s noch "
                + weak.left() + "/" + start);
        assertTrue(strong <= 12 * TPS, "Moos bei 45 bar: " + seconds(strong));
        assertTrue(edge > 2 * strong, "knapp über der Schwelle deutlich langsamer");
        assertTrue(weak.left() > start / 2, "Moos unter 23 bar kaum: noch " + weak.left());
    }

    @Test
    void algaeNeedFoamDwellAndRinse() {
        Rig plain = new Rig().dirty(DirtKind.ALGAE);
        plain.spray(Mode.NORMAL, 120.0, 20 * TPS);
        int start = 16 * DirtFace.MAX_AMOUNT;
        Rig early = new Rig().dirty(DirtKind.ALGAE);
        early.foamAndWait(TPS, 0);
        early.spray(Mode.NORMAL, 120.0, 3 * TPS);
        Rig proper = new Rig().dirty(DirtKind.ALGAE);
        proper.foamAndWait(TPS, DWELL_TICKS);
        assertEquals(DirtFace.MAX_FOAM, proper.foam(), "eine Sekunde Schaum deckt die Fläche");
        int rinse = proper.ticksToClean(Mode.NORMAL, 120.0, 20 * TPS);
        System.out.println("[Algen] ohne Schaum nach 20 s noch " + plain.left() + "/" + start + ", zu früh gespült nach 3 s noch " + early.left()
                + ", mit Schaum + 60 s Einwirkzeit gespült in " + seconds(rinse));
        assertTrue(plain.left() > start / 2, "ohne Schaum sehr langsam");
        assertTrue(early.left() > start / 2, "zu früh spülen wirkt kaum");
        assertTrue(rinse <= 5 * TPS, "Schaum, Einwirkzeit, Spülen: " + seconds(rinse));
    }

    @Test
    void limeIgnoresPressureAndNeedsFoam() {
        Rig pressure = new Rig().dirty(DirtKind.LIME);
        pressure.spray(Mode.HIGH, 150.0, 60 * TPS);
        int start = 16 * DirtFace.MAX_AMOUNT;
        Rig proper = new Rig().dirty(DirtKind.LIME);
        proper.foamAndWait(TPS, DWELL_TICKS);
        int rinse = proper.ticksToClean(Mode.NORMAL, 120.0, 20 * TPS);
        System.out.println("[Kalk] 60 s HOCH 150 bar: noch " + pressure.left() + "/" + start + ", Schaum + Einwirkzeit + Spülen " + seconds(rinse));
        assertEquals(start, pressure.left(), "Druck hilft bei Kalk nicht");
        assertTrue(rinse <= 6 * TPS, "Kalk mit Schaum: " + seconds(rinse));
    }

    @Test
    void rustNeedsFoamPressureHelpsALittle() {
        Rig low = new Rig().dirty(DirtKind.RUST);
        low.spray(Mode.NORMAL, 30.0, 20 * TPS);
        Rig high = new Rig().dirty(DirtKind.RUST);
        high.spray(Mode.NORMAL, 150.0, 20 * TPS);
        Rig proper = new Rig().dirty(DirtKind.RUST);
        proper.foamAndWait(TPS, DWELL_TICKS);
        int rinse = proper.ticksToClean(Mode.NORMAL, 120.0, 20 * TPS);
        int start = 16 * DirtFace.MAX_AMOUNT;
        System.out.println("[Rost] ohne Schaum 20 s: 30 bar noch " + low.left() + ", 150 bar noch " + high.left() + "/" + start
                + ", mit Schaum " + seconds(rinse));
        assertTrue(high.left() < low.left(), "Druck hilft etwas");
        assertTrue(high.left() > 0, "ohne Schaum nicht sauber");
        assertTrue(rinse <= 6 * TPS, "Rost mit Schaum: " + seconds(rinse));
    }

    @Test
    void foamStampIsNotResetAndRinseRemovesFoam() {
        Rig rig = new Rig().dirty(DirtKind.ALGAE);
        rig.spray(Mode.FOAM, 25.0, 4);
        DirtFace face = rig.map.get(TARGET, Direction.SOUTH);
        assertNotNull(face);
        long first = face.foamTick();
        assertTrue(face.foam() > 0);
        rig.now += 200;
        rig.spray(Mode.FOAM, 25.0, 10);
        assertEquals(first, face.foamTick(), "nachschäumen setzt die Einwirkzeit nicht zurück");
        rig.spray(Mode.NORMAL, 120.0, 10 * TPS);
        assertEquals(0, rig.foam(), "Spülen wäscht den Schaum ab");
    }

    @Test
    void sprayReachesNeighbourFacesOnThePlane() {
        Rig rig = new Rig();
        BlockPos right = TARGET.east();
        DirtFace face = rig.map.getOrCreate(right, Direction.SOUTH);
        face.set(DirtFace.index(0, 1), DirtKind.DIRT, 15);
        face.set(DirtFace.index(0, 2), DirtKind.DIRT, 15);
        rig.map.changed(right, Direction.SOUTH);
        double perHit = 21.0 / 60.0 / TPS;
        for (int t = 0; t < 4 * TPS; t++) {
            DirtCleaner.apply(rig.map, rig.surface, List.of(new JetHit(TARGET, Direction.SOUTH, new Vec3(2.95, 66.5, 1.0), 0.25, perHit, 120.0, 1.0,
                    false)), rig.now++, REFERENCE, false);
        }
        DirtFace after = rig.map.get(right, Direction.SOUTH);
        assertTrue(after == null || after.total() == 0, "Nachbarfläche am Rand mitgereinigt");
    }

    record Wd4Jet(String name, double nozzleBar, double litresPerMinute, double wallBar, boolean foam, double nozzleLitresPerMinute) {
    }

    static Wd4Jet wd4Jet(SprayMode mode, double distance) {
        WaterPhysics.Flow flow = WaterPhysics.solve(mode, WaterPhysics.PUMP_DEFAULT, 10.0, 30.0);
        JetSim jet = new JetSim(11L);
        double[] sums = new double[2];
        JetSim.World world = (x0, y0, z0, x1, y1, z1) -> z0 > -distance && z1 <= -distance ? new JetSim.Contact((z0 + distance) / (z0 - z1), 0.0, 0.0, 1.0, null) : null;
        JetSim.Sink sink = hit -> {
            sums[0] += hit.waterKg();
            sums[1] += hit.waterKg() * hit.impactBar();
        };
        boolean foam = mode == SprayMode.FOAM;
        int packets = mode == SprayMode.HIGH ? 10 : foam ? 6 : 8;
        for (int i = 0; i < 40; i++) {
            jet.emit(new Vector3d(0.0, 20.0, 0.0), new Vector3d(0.0, 0.0, -1.0), new Vector3d(1.0, 0.0, 0.0), new Vector3d(), flow.bar(),
                    flow.litersPerMinute(), Nozzle.ROTOR, foam, packets, 0.05);
            jet.step(0.05, world, AirField.STILL, sink);
        }
        for (int i = 0; i < 60 && jet.count() > 0; i++) {
            jet.step(0.05, world, AirField.STILL, sink);
        }
        double share = sums[0] / jet.emittedKg();
        return new Wd4Jet(mode.name(), flow.bar(), flow.litersPerMinute() * share, sums[0] > 0.0 ? sums[1] / sums[0] : 0.0, foam, flow.litersPerMinute());
    }

    private static double sec(int ticks) {
        return ticks == Integer.MAX_VALUE ? Double.POSITIVE_INFINITY : ticks / (double) TPS;
    }

    @Test
    void wd4CleaningTableAtHoldablePressure() {
        double distance = 2.5;
        Wd4Jet rinse = wd4Jet(SprayMode.RINSE, distance);
        Wd4Jet foam = wd4Jet(SprayMode.FOAM, distance);
        System.out.printf(Locale.ROOT, "[WD-4 Tabelle] Pumpe %d bar, Düse in %.1f m: NORMAL %.0f bar an der Düse, %.1f l/min an der Wand, %.1f bar an der Wand; Schaum %.1f l/min, %.1f bar%n",
                WaterPhysics.PUMP_DEFAULT, distance, rinse.nozzleBar(), rinse.litresPerMinute(), rinse.wallBar(), foam.litresPerMinute(), foam.wallBar());
        int limit = 120 * TPS;
        StringBuilder table = new StringBuilder("[WD-4 Tabelle] Art | Druck/Wasser (NORMAL) | Schaum + Einwirken + Spülen (Schaum s + Spülen s)\n");
        double[][] result = new double[DirtKind.values().length][3];
        for (DirtKind kind : DirtKind.values()) {
            double plain = sec(new Rig().dirty(kind).ticksToClean(rinse, limit));
            Rig treated = new Rig().dirty(kind);
            double foamSeconds = sec(treated.ticksToFoam(foam, 10 * TPS));
            treated.now += DWELL_TICKS;
            double rinseSeconds = sec(treated.ticksToClean(rinse, limit));
            result[kind.ordinal()] = new double[]{plain, foamSeconds, rinseSeconds};
            table.append(String.format(Locale.ROOT, "  %-5s | %6.2f s | %6.2f s (%.2f + %.2f)%n", kind.id(), plain, foamSeconds + rinseSeconds, foamSeconds,
                    rinseSeconds));
        }
        System.out.print(table);
        double[] dirt = result[DirtKind.DIRT.ordinal()];
        double[] soot = result[DirtKind.SOOT.ordinal()];
        double[] moss = result[DirtKind.MOSS.ordinal()];
        assertTrue(dirt[0] >= 2.5 && dirt[0] <= 3.5, "Schmutz ≈ 3 s/m²: " + dirt[0]);
        assertTrue(soot[0] >= 8.0 && soot[0] <= 10.0, "Ruß 8–10 s: " + soot[0]);
        assertTrue(moss[0] >= 8.5 && moss[0] <= 11.5, "Moos über Druck ≈ 10 s: " + moss[0]);
        assertTrue(moss[1] + moss[2] >= 5.0 && moss[1] + moss[2] <= 7.0, "Moos über Schaum ≈ 6 s: " + (moss[1] + moss[2]));
        for (DirtKind kind : new DirtKind[]{DirtKind.ALGAE, DirtKind.LIME, DirtKind.RUST}) {
            double[] r = result[kind.ordinal()];
            double treated = r[1] + r[2];
            assertTrue(treated >= 4.0 && treated <= 6.0, kind + " über Schaum 4–6 s: " + treated);
            assertTrue(r[0] >= 120.0, kind + " ohne Schaum in 120 s sauber: " + r[0]);
        }
    }

    @Test
    void foamRinsesOffFasterThanDirt() {
        Wd4Jet rinse = wd4Jet(SprayMode.RINSE, 2.5);
        Wd4Jet foam = wd4Jet(SprayMode.FOAM, 2.5);
        double dirt = sec(new Rig().dirty(DirtKind.DIRT).ticksToClean(rinse, 120 * TPS));
        for (boolean dirty : new boolean[]{false, true}) {
            Rig rig = new Rig();
            if (dirty) {
                rig.dirty(DirtKind.ALGAE);
            }
            rig.ticksToFoam(foam, 10 * TPS);
            rig.now += DWELL_TICKS;
            int ticks = 0;
            while (rig.foam() > 0 && ticks < 120 * TPS) {
                rig.spray(rinse.litresPerMinute(), rinse.wallBar(), false, 1);
                ticks++;
            }
            double gone = sec(ticks);
            System.out.printf(Locale.ROOT, "[Schaum] Fläche %s: Schaum nach %.2f s abgespült, Schmutz braucht %.2f s%n", dirty ? "mit Algen" : "sauber", gone, dirt);
            assertTrue(gone <= 2.0, "Schaum spült sich in höchstens 2 s/m² ab: " + gone);
            assertTrue(gone < dirt, "Schaum geht leichter ab als Schmutz: " + gone + " / " + dirt);
        }
    }

    private static final DirtKind[] CHEMICAL = {DirtKind.ALGAE, DirtKind.LIME, DirtKind.RUST};

    record Level(CleaningSpeed speed, int[] plain, int[] foam, int[] rinse, int[] untreatedLeft, int[] earlyLeft, int foamGone) {
        double seconds(int ticks) {
            return sec(ticks);
        }
    }

    private static long scaled(int ticksAtReference, CleaningSpeed speed) {
        return Math.round(ticksAtReference * CleaningSpeed.factor(CleaningSpeed.REFERENCE) / speed.factor());
    }

    private static int limit(int secondsAtReference, CleaningSpeed speed) {
        return (int) Math.min(Integer.MAX_VALUE, scaled(secondsAtReference * TPS, speed));
    }

    private static Level measure(CleaningSpeed speed, Wd4Jet rinse, Wd4Jet foam) {
        int kinds = DirtKind.values().length;
        int[] plain = new int[kinds];
        int[] foamTicks = new int[kinds];
        int[] rinseTicks = new int[kinds];
        int[] untreated = new int[kinds];
        int[] early = new int[kinds];
        for (DirtKind kind : DirtKind.values()) {
            Rig treated = new Rig().at(speed).dirty(kind);
            foamTicks[kind.ordinal()] = treated.ticksToFoam(foam, limit(10, speed));
            treated.now += speed.dwellTicks();
            rinseTicks[kind.ordinal()] = treated.ticksToClean(rinse, limit(60, speed));
            if (kind.chemical()) {
                int window = 2 * (foamTicks[kind.ordinal()] + rinseTicks[kind.ordinal()]);
                Rig plainRig = new Rig().at(speed).dirty(kind);
                plainRig.spray(rinse.litresPerMinute(), rinse.wallBar(), false, window);
                untreated[kind.ordinal()] = plainRig.left();
                plain[kind.ordinal()] = plainRig.left() == 0 ? window : Integer.MAX_VALUE;
                Rig hurried = new Rig().at(speed).dirty(kind);
                hurried.ticksToFoam(foam, limit(10, speed));
                hurried.spray(rinse.litresPerMinute(), rinse.wallBar(), false, rinseTicks[kind.ordinal()]);
                early[kind.ordinal()] = hurried.left();
            } else {
                plain[kind.ordinal()] = new Rig().at(speed).dirty(kind).ticksToClean(rinse, limit(60, speed));
            }
        }
        Rig clean = new Rig().at(speed);
        clean.ticksToFoam(foam, limit(10, speed));
        clean.now += speed.dwellTicks();
        int gone = 0;
        int cap = limit(30, speed);
        while (clean.foam() > 0 && gone < cap) {
            clean.spray(rinse.litresPerMinute(), rinse.wallBar(), false, 1);
            gone++;
        }
        return new Level(speed, plain, foamTicks, rinseTicks, untreated, early, clean.foam() == 0 ? gone : Integer.MAX_VALUE);
    }

    private static String table(Level level, Wd4Jet rinse, Wd4Jet foam) {
        StringBuilder out = new StringBuilder(String.format(Locale.ROOT,
                "[Stufe %s] Faktor %s, Einwirkzeit %s, Lockerung %s, Antrocknen %s nach dem Einwirken%n", CleaningSpeed.label(level.speed().level()),
                level.speed().factor(), clock(level.speed().dwellTicks()), clock(level.speed().looseTicks()), clock(level.speed().dryTicks())));
        out.append(String.format(Locale.ROOT, "[Stufe %s] Art   | nur Spülen: s/m², l/m² Düse (Wand) | Schaum-Weg: Schaum s + Spülen s, l/m² Düse (Wand), dazu Einwirkzeit%n",
                CleaningSpeed.label(level.speed().level())));
        for (DirtKind kind : DirtKind.values()) {
            int i = kind.ordinal();
            double plain = sec(level.plain()[i]);
            double foamS = sec(level.foam()[i]);
            double rinseS = sec(level.rinse()[i]);
            String direct = Double.isFinite(plain) ? String.format(Locale.ROOT, "%7.1f s, %6.1f l (%5.1f)", plain, plain * rinse.nozzleLitresPerMinute() / 60.0,
                    plain * rinse.litresPerMinute() / 60.0) : "      nie (unter halb)";
            double nozzle = (foamS * foam.nozzleLitresPerMinute() + rinseS * rinse.nozzleLitresPerMinute()) / 60.0;
            double wall = (foamS * foam.litresPerMinute() + rinseS * rinse.litresPerMinute()) / 60.0;
            out.append(String.format(Locale.ROOT, "[Stufe %s] %-5s | %s | %6.1f s + %7.1f s, %6.1f l (%5.1f)%n", CleaningSpeed.label(level.speed().level()),
                    kind.id(), direct, foamS, rinseS, nozzle, wall));
        }
        out.append(String.format(Locale.ROOT, "[Stufe %s] Einschäumen %.1f l/m² an der Wand, Schaum abspülen %.1f s/m²%n",
                CleaningSpeed.label(level.speed().level()), DirtFace.MAX_FOAM / Removal.FOAM_PER_KG / level.speed().factor(), sec(level.foamGone())));
        return out.toString();
    }

    private static String clock(long ticks) {
        long seconds = Math.round(ticks / (double) TPS);
        return seconds >= 3600 ? String.format(Locale.ROOT, "%d:%02d:%02d h", seconds / 3600, seconds / 60 % 60, seconds % 60)
                : String.format(Locale.ROOT, "%d:%02d min", seconds / 60, seconds % 60);
    }

    @Test
    void levelZeroIsRealisticAndTicksAreSafe() {
        assertEquals(1.0, CleaningSpeed.factor(CleaningSpeed.REALISTIC));
        assertEquals(16.0, CleaningSpeed.factor(CleaningSpeed.REFERENCE));
        assertEquals(1.0 / 32.0, CleaningSpeed.factor(CleaningSpeed.MIN));
        assertEquals(CleaningSpeed.factor(CleaningSpeed.MAX), CleaningSpeed.factor(99));
        assertEquals(CleaningSpeed.factor(CleaningSpeed.MIN), CleaningSpeed.factor(Integer.MIN_VALUE));
        CleaningSpeed real = CleaningSpeed.of(CleaningSpeed.REALISTIC);
        assertEquals(16 * 60 * TPS, real.dwellTicks());
        assertEquals(60 * TPS, CleaningSpeed.reference().dwellTicks());
        assertEquals(600 * TPS, CleaningSpeed.reference().dryTicks());
        assertEquals(60 * TPS, CleaningSpeed.reference().looseTicks());
        assertEquals(1, CleaningSpeed.ticks(0.0, CleaningSpeed.MAX));
        assertEquals(1, CleaningSpeed.ticks(Double.NaN, 0));
        assertEquals(1, CleaningSpeed.ticks(-5.0, 0));
        assertEquals(Integer.MAX_VALUE, CleaningSpeed.ticks(1.0e12, CleaningSpeed.MIN));
        assertEquals(Integer.MAX_VALUE, CleaningSpeed.ticks(Double.POSITIVE_INFINITY, 0));
        for (int level = CleaningSpeed.MIN; level <= CleaningSpeed.MAX; level++) {
            CleaningSpeed speed = CleaningSpeed.of(level);
            assertEquals(level, speed.level());
            assertEquals(Math.pow(2.0, level), speed.factor());
            assertEquals(Math.round(Removal.DWELL_SECONDS * TPS / speed.factor()), speed.dwellTicks(), "Einwirkzeit Stufe " + level);
            assertTrue(speed.dwellTicks() >= 1 && speed.looseTicks() >= 1 && speed.dryTicks() >= 1);
            assertTrue((long) speed.dwellTicks() + speed.dryTicks() > 0L);
        }
        assertEquals("+4", CleaningSpeed.label(4));
        assertEquals("0", CleaningSpeed.label(0));
        assertEquals("-5", CleaningSpeed.label(-9));
    }

    @Test
    void everyLevelKeepsTheRulesAndScalesTheTimes() {
        Wd4Jet rinse = wd4Jet(SprayMode.RINSE, 2.5);
        Wd4Jet foam = wd4Jet(SprayMode.FOAM, 2.5);
        int start = 16 * DirtFace.MAX_AMOUNT;
        Level[] levels = new Level[CleaningSpeed.MAX - CleaningSpeed.MIN + 1];
        for (int levelId = CleaningSpeed.MIN; levelId <= CleaningSpeed.MAX; levelId++) {
            CleaningSpeed speed = CleaningSpeed.of(levelId);
            Level level = measure(speed, rinse, foam);
            levels[levelId - CleaningSpeed.MIN] = level;
            String name = "Stufe " + CleaningSpeed.label(levelId) + ": ";
            int dirt = level.plain()[DirtKind.DIRT.ordinal()];
            assertTrue(level.foamGone() < dirt, name + "Schaum geht leichter ab als Schmutz: " + level.foamGone() + " / " + dirt);
            assertTrue(level.plain()[DirtKind.MOSS.ordinal()] < Integer.MAX_VALUE, name + "Moos über Druck");
            assertTrue(level.rinse()[DirtKind.MOSS.ordinal()] < Integer.MAX_VALUE, name + "Moos über Schaum");
            for (DirtKind kind : CHEMICAL) {
                int i = kind.ordinal();
                assertTrue(level.rinse()[i] < Integer.MAX_VALUE, name + kind + " mit Schaum und Einwirkzeit");
                assertTrue(level.untreatedLeft()[i] > start / 2, name + kind + " ohne Schaum: noch " + level.untreatedLeft()[i]);
                assertTrue(level.earlyLeft()[i] > start / 2, name + kind + " ohne Einwirkzeit: noch " + level.earlyLeft()[i]);
            }
        }
        Level finest = levels[0];
        StringBuilder scaling = new StringBuilder("[Tempo] Stufe | Schmutz | Ruß | Moos Druck | Schaum auf | Algen spülen | Schaum ab: Sekunden (Abweichung von 2^Stufe in %)\n");
        for (int levelId = CleaningSpeed.MAX; levelId >= CleaningSpeed.MIN; levelId--) {
            Level level = levels[levelId - CleaningSpeed.MIN];
            int[][] pairs = {
                    {finest.plain()[DirtKind.DIRT.ordinal()], level.plain()[DirtKind.DIRT.ordinal()]},
                    {finest.plain()[DirtKind.SOOT.ordinal()], level.plain()[DirtKind.SOOT.ordinal()]},
                    {finest.plain()[DirtKind.MOSS.ordinal()], level.plain()[DirtKind.MOSS.ordinal()]},
                    {finest.foam()[DirtKind.DIRT.ordinal()], level.foam()[DirtKind.DIRT.ordinal()]},
                    {finest.rinse()[DirtKind.ALGAE.ordinal()], level.rinse()[DirtKind.ALGAE.ordinal()]},
                    {finest.foamGone(), level.foamGone()}
            };
            double tolerance = levelId >= CleaningSpeed.REFERENCE ? 0.2 : 0.02;
            scaling.append(String.format(Locale.ROOT, "[Tempo] %5s", CleaningSpeed.label(levelId)));
            for (int[] pair : pairs) {
                double ideal = pair[0] * CleaningSpeed.factor(CleaningSpeed.MIN) / CleaningSpeed.factor(levelId);
                double off = pair[1] - ideal;
                assertTrue(Math.abs(off) <= 2.0 + tolerance * ideal, "Stufe " + CleaningSpeed.label(levelId) + ": " + pair[1] + " statt " + ideal + " Ticks");
                scaling.append(String.format(Locale.ROOT, " | %8.2f (%+5.1f)", sec(pair[1]), 100.0 * off / ideal));
            }
            scaling.append('\n');
        }
        System.out.print(table(levels[CleaningSpeed.REALISTIC - CleaningSpeed.MIN], rinse, foam));
        System.out.print(table(levels[CleaningSpeed.REFERENCE - CleaningSpeed.MIN], rinse, foam));
        System.out.print(scaling);
    }
}
