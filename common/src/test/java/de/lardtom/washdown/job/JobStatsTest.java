package de.lardtom.washdown.job;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class JobStatsTest {
    @Test
    void distanceMeanAndSpread() {
        JobStats stats = new JobStats();
        for (double d : new double[]{2.0, 2.0, 3.0, 3.0}) {
            stats.distance(d);
        }
        stats.distance(Double.POSITIVE_INFINITY);
        stats.distance(-1.0);
        JobStats.Summary s = stats.summary(0.5);
        assertEquals(4, s.distSamples());
        assertEquals(2.5, s.distMean(), 1.0e-9);
        assertEquals(0.5, s.distStd(), 1.0e-9);
    }

    @Test
    void driftCountsOnlyAlongTheJetPerBurst() {
        JobStats stats = new JobStats();
        stats.spray(true, 10.0, 10.0, 0.0, -1.0);
        stats.spray(true, 13.0, 10.0, 0.0, -1.0);
        assertEquals(0.0, stats.summary(0).driftMax(), 1.0e-9, "seitlich zählt nicht");
        stats.spray(true, 13.0, 10.8, 0.0, -1.0);
        assertEquals(0.8, stats.summary(0).driftMax(), 1.0e-9);
        stats.spray(false, 0.0, 0.0, 0.0, -1.0);
        stats.spray(true, 50.0, 50.0, 1.0, 0.0);
        stats.spray(true, 50.3, 50.0, 1.0, 0.0);
        assertEquals(0.8, stats.summary(0).driftMax(), 1.0e-9, "neuer Ansatzpunkt je Strahl");
    }

    @Test
    void contactsAreCountedOncePerTouch() {
        JobStats stats = new JobStats();
        for (int i = 0; i < 5; i++) {
            stats.contact(true);
        }
        for (int i = 0; i < 3; i++) {
            stats.contact(false);
        }
        stats.contact(true);
        assertEquals(1, stats.summary(0).contacts(), "kurzes Abheben ist derselbe Kontakt");
        for (int i = 0; i < JobStats.CONTACT_REARM_TICKS; i++) {
            stats.contact(false);
        }
        stats.contact(true);
        assertEquals(2, stats.summary(0).contacts());
    }

    @Test
    void tippingOverIsOneCrashUntilLevelAgain() {
        JobStats stats = new JobStats();
        for (double tilt : new double[]{20.0, 50.0, 80.0, 40.0, 70.0}) {
            stats.tick(false);
            stats.tilt(tilt);
        }
        assertEquals(1, stats.summary(0).crashes());
        for (int i = 0; i < JobStats.TILT_REARM_TICKS - 1; i++) {
            stats.tick(false);
            stats.tilt(10.0);
        }
        stats.tick(false);
        stats.tilt(46.0);
        assertEquals(1, stats.summary(0).crashes(), "Taumeln ohne zwei Sekunden waagerecht ist derselbe Absturz");
        for (int i = 0; i < JobStats.TILT_REARM_TICKS; i++) {
            stats.tick(false);
            stats.tilt(10.0);
        }
        stats.tick(false);
        stats.tilt(46.0);
        assertEquals(2, stats.summary(0).crashes());
    }

    @Test
    void crashesCloseTogetherCountOnce() {
        JobStats stats = new JobStats();
        stats.tick(false);
        stats.crash();
        stats.tick(false);
        stats.crash();
        stats.tilt(90.0);
        assertEquals(1, stats.summary(0).crashes(), "Aufprall, Meldung und Kippen in einer Sekunde sind ein Absturz");
        for (int i = 0; i < JobStats.CRASH_MERGE_TICKS; i++) {
            stats.tick(false);
        }
        stats.crash();
        assertEquals(2, stats.summary(0).crashes());
    }

    @Test
    void contactReportsOnlyNewTouches() {
        JobStats stats = new JobStats();
        assertEquals(true, stats.contact(true));
        assertEquals(false, stats.contact(true));
        assertEquals(false, stats.contact(false));
        assertEquals(false, stats.contact(true));
    }

    @Test
    void stageChangesNearTheWallAndLoopsAndAttitude() {
        JobStats stats = new JobStats();
        stats.stageChange(2.9);
        stats.stageChange(3.1);
        stats.stageChange(Double.POSITIVE_INFINITY);
        stats.loop(true);
        stats.loop(true);
        stats.loop(false);
        stats.loop(true);
        for (int i = 0; i < JobStats.LOOP_REARM_TICKS; i++) {
            stats.loop(false);
        }
        stats.loop(true);
        for (int i = 0; i < 40; i++) {
            stats.tick(i < 10);
        }
        stats.water(1.5);
        stats.water(-3.0);
        stats.water(Double.NaN);
        JobStats.Summary s = stats.summary(1.7);
        assertEquals(1, s.stageChanges());
        assertEquals(2, s.loops());
        assertEquals(0.5, s.attitudeSeconds(), 1.0e-9);
        assertEquals(2.0, s.seconds(), 1.0e-9);
        assertEquals(1.5, s.water(), 1.0e-9);
        assertEquals(1.0, s.coverage(), 1.0e-9);
    }
}
