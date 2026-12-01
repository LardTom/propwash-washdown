package de.lardtom.washdown.dirt;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FaceReadoutTest {
    private static final CleaningSpeed REAL = CleaningSpeed.of(CleaningSpeed.REALISTIC);
    private static final CleaningSpeed GAME = CleaningSpeed.reference();

    private static DirtFace face(DirtKind kind, int cells, int amount) {
        DirtFace face = new DirtFace();
        for (int i = 0; i < cells; i++) {
            face.set(i, kind, amount);
        }
        return face;
    }

    @Test
    void percentIsRemainingAgainstFullyDirty() {
        assertEquals(100, FaceReadout.percent(16 * 15, 16));
        assertEquals(50, FaceReadout.percent(8 * 15, 16));
        assertEquals(1, FaceReadout.percent(1, 16), "Rest bleibt sichtbar");
        assertEquals(0, FaceReadout.percent(0, 16));
        assertEquals(100, FaceReadout.percent(8 * 15, 8), "Platte mit halber Fläche");
        assertEquals(100, FaceReadout.percent(16 * 15, 0), "ohne Formdaten volle Fläche");
        assertEquals(64, FaceReadout.percent(153, 16));
        assertEquals(65, FaceReadout.percent(154, 16), "aufgerundet");
    }

    @Test
    void barHasTenStepsAndShowsAnyRest() {
        assertEquals("[######----]", FaceReadout.bar(64));
        assertEquals("[##########]", FaceReadout.bar(100));
        assertEquals("[----------]", FaceReadout.bar(0));
        assertEquals("[#---------]", FaceReadout.bar(1));
        assertEquals("[##########]", FaceReadout.bar(250));
    }

    @Test
    void clockRoundsUpAndShowsHours() {
        assertEquals("0:00", FaceReadout.clock(0));
        assertEquals("0:01", FaceReadout.clock(1));
        assertEquals("6:05", FaceReadout.clock(365 * 20));
        assertEquals("16:00", FaceReadout.clock(REAL.dwellTicks()));
        assertEquals("8:32:00", FaceReadout.clock(CleaningSpeed.of(CleaningSpeed.MIN).dwellTicks()));
        assertEquals("0:00", FaceReadout.clock(-40));
    }

    @Test
    void biggestTwoKindsFirstWithMethod() {
        DirtFace face = new DirtFace();
        for (int i = 0; i < 10; i++) {
            face.set(i, DirtKind.MOSS, 15);
        }
        face.set(10, DirtKind.DIRT, 4);
        face.set(11, DirtKind.DIRT, 4);
        face.set(12, DirtKind.RUST, 15);
        FaceReadout.Reading reading = FaceReadout.read(face, 16, 100L, GAME);
        assertEquals(FaceReadout.Foam.NONE, reading.foam());
        assertEquals(List.of(new FaceReadout.Share(DirtKind.MOSS, 63), new FaceReadout.Share(DirtKind.RUST, 7)), reading.dirt());
        assertEquals(FaceReadout.Method.PRESSURE, FaceReadout.method(DirtKind.MOSS));
        assertEquals(FaceReadout.Method.WATER, FaceReadout.method(DirtKind.DIRT));
        assertEquals(FaceReadout.Method.WATER, FaceReadout.method(DirtKind.SOOT));
        for (DirtKind kind : new DirtKind[]{DirtKind.ALGAE, DirtKind.LIME, DirtKind.RUST}) {
            assertEquals(FaceReadout.Method.FOAM, FaceReadout.method(kind));
        }
    }

    @Test
    void cleanOrMissingFaceShowsNothing() {
        assertSame(FaceReadout.NONE, FaceReadout.read(null, 16, 0L, GAME));
        assertTrue(FaceReadout.read(new DirtFace(), 16, 0L, GAME).empty());
    }

    @Test
    void foamDwellProgressAndRemainingFollowTheSpeed() {
        for (CleaningSpeed speed : new CleaningSpeed[]{REAL, GAME, CleaningSpeed.of(CleaningSpeed.MIN), CleaningSpeed.of(CleaningSpeed.MAX)}) {
            int dwell = speed.dwellTicks();
            DirtFace face = face(DirtKind.ALGAE, 16, 15);
            face.setFoam(15, 1000L);
            FaceReadout.Reading start = FaceReadout.read(face, 16, 1000L, speed);
            assertEquals(FaceReadout.Foam.DWELL, start.foam());
            assertEquals(0, start.progress());
            assertEquals(dwell, start.remainingTicks());
            FaceReadout.Reading mid = FaceReadout.read(face, 16, 1000L + dwell * 62L / 100L, speed);
            assertEquals(62, mid.progress(), "Stufe " + speed.level());
            assertEquals(dwell - dwell * 62L / 100L, mid.remainingTicks());
            FaceReadout.Reading almost = FaceReadout.read(face, 16, 1000L + dwell - 1, speed);
            assertEquals(FaceReadout.Foam.DWELL, almost.foam());
            assertTrue(almost.progress() <= 99);
            FaceReadout.Reading ready = FaceReadout.read(face, 16, 1000L + dwell, speed);
            assertEquals(FaceReadout.Foam.READY, ready.foam());
            assertFalse(ready.drySoon());
            assertEquals(speed.dryTicks(), ready.dryTicks());
            long warnAt = 1000L + dwell + speed.dryTicks() - speed.dryTicks() / FaceReadout.DRY_WARNING_SHARE;
            assertFalse(FaceReadout.read(face, 16, warnAt - 1, speed).drySoon());
            FaceReadout.Reading drying = FaceReadout.read(face, 16, warnAt, speed);
            assertTrue(drying.drySoon());
            assertEquals(speed.dryTicks() / FaceReadout.DRY_WARNING_SHARE, drying.dryTicks());
            assertEquals(List.of(new FaceReadout.Share(DirtKind.ALGAE, 100)), drying.dirt());
        }
        DirtFace face = face(DirtKind.ALGAE, 16, 15);
        face.setFoam(15, 1000L);
        FaceReadout.Reading real = FaceReadout.read(face, 16, 1000L + 62 * 20L * 960L / 100L, REAL);
        assertEquals(62, real.progress());
        assertEquals("6:05", FaceReadout.clock(real.remainingTicks()));
    }

    @Test
    void clientClockBehindServerStampCountsAsJustFoamed() {
        DirtFace face = face(DirtKind.LIME, 4, 15);
        face.setFoam(5, 5000L);
        FaceReadout.Reading reading = FaceReadout.read(face, 16, 4990L, GAME);
        assertEquals(FaceReadout.Foam.DWELL, reading.foam());
        assertEquals(0, reading.progress());
        assertEquals(GAME.dwellTicks(), reading.remainingTicks());
    }

    @Test
    void loosenedWindowCountsDownThenDisappears() {
        DirtFace face = face(DirtKind.RUST, 2, 15);
        face.loosen(2000L);
        FaceReadout.Reading open = FaceReadout.read(face, 16, 2000L + 100L, REAL);
        assertEquals(FaceReadout.Foam.LOOSE, open.foam());
        assertEquals(REAL.looseTicks() - 100L, open.remainingTicks());
        FaceReadout.Reading closed = FaceReadout.read(face, 16, 2001L + REAL.looseTicks(), REAL);
        assertEquals(FaceReadout.Foam.NONE, closed.foam());
        assertEquals(1, closed.dirt().size());
        DirtFace clean = new DirtFace();
        clean.loosen(2000L);
        assertTrue(FaceReadout.read(clean, 16, 2001L + GAME.looseTicks(), GAME).empty());
        assertEquals(FaceReadout.Foam.LOOSE, FaceReadout.read(clean, 16, 2000L + GAME.looseTicks(), GAME).foam());
    }
}
