package de.lardtom.washdown.job;

import de.lardtom.washdown.dirt.CleaningSpeed;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JobScoreTest {
    private static final double REF = 100.0;

    private static JobStats.Summary run(double seconds, double coverage, double water, double mean, double spread, double drift, int contacts, int crashes,
                                        int stages, double attitude, int loops) {
        return new JobStats.Summary(seconds, coverage, water, mean, spread, 500, drift, contacts, crashes, stages, attitude, loops);
    }

    private static JobStats.Summary perfect() {
        return run(REF, 1.0, JobScore.referenceWater(REF), 2.5, 0.1, 0.0, 0, 0, 0, 0.0, 0);
    }

    @Test
    void weightsAddUpToAThousand() {
        assertEquals(JobScore.MAX, (int) (JobScore.COVER_POINTS + JobScore.TIME_POINTS + JobScore.WATER_POINTS + JobScore.DISTANCE_POINTS
                + JobScore.DRIFT_POINTS));
        assertEquals(JobScore.MAX, JobScore.score(perfect(), REF).score());
    }

    @Test
    void referenceTimeAddsDwellOnlyForFoamDirt() {
        assertEquals(JobScore.BASE_SECONDS + 30.0, JobScore.referenceSeconds(30.0, false, CleaningSpeed.REFERENCE), 1.0e-9);
        assertEquals(JobScore.BASE_SECONDS + 30.0 + 60.0, JobScore.referenceSeconds(30.0, true, CleaningSpeed.REFERENCE), 1.0e-9);
        assertEquals(JobScore.BASE_SECONDS + 480.0 + 960.0, JobScore.referenceSeconds(30.0, true, CleaningSpeed.REALISTIC), 1.0e-9);
        assertEquals(JobScore.BASE_SECONDS + 15.0 + 30.0, JobScore.referenceSeconds(30.0, true, CleaningSpeed.MAX), 1.0e-9);
        assertEquals(JobScore.BASE_SECONDS + 30.0 * 512.0, JobScore.referenceSeconds(30.0, false, CleaningSpeed.MIN), 1.0e-9);
        assertEquals(16.0 / 60.0 * 90.0, JobScore.referenceWater(90.0), 1.0e-9);
    }

    @Test
    void slowerAndWetterCostsPoints() {
        int base = JobScore.score(perfect(), REF).score();
        int slow = JobScore.score(run(2 * REF, 1.0, JobScore.referenceWater(REF), 2.5, 0.1, 0.0, 0, 0, 0, 0.0, 0), REF).score();
        int wet = JobScore.score(run(REF, 1.0, 3 * JobScore.referenceWater(REF), 2.5, 0.1, 0.0, 0, 0, 0, 0.0, 0), REF).score();
        assertEquals(base - 125, slow);
        assertEquals(base - 100, wet);
    }

    @Test
    void distanceBandAndSpread() {
        assertEquals(1.0, JobScore.distanceQuality(2.9, 0.2, 10), 1.0e-9);
        assertEquals(1.0, JobScore.distanceQuality(2.1, 0.25, 10), 1.0e-9);
        assertEquals(0.5, JobScore.distanceQuality(4.5, 0.25, 10), 1.0e-9);
        assertEquals(0.5, JobScore.distanceQuality(2.5, 1.0, 10), 1.0e-9);
        assertEquals(0.0, JobScore.distanceQuality(2.5, 0.0, 0), 1.0e-9);
    }

    @Test
    void penalties() {
        int base = JobScore.score(perfect(), REF).score();
        assertEquals(base - 25, JobScore.score(run(REF, 1.0, JobScore.referenceWater(REF), 2.5, 0.1, 0.0, 1, 0, 0, 0.0, 0), REF).score());
        assertEquals(base - 150, JobScore.score(run(REF, 1.0, JobScore.referenceWater(REF), 2.5, 0.1, 0.0, 0, 1, 0, 0.0, 0), REF).score());
        assertEquals(base - 15, JobScore.score(run(REF, 1.0, JobScore.referenceWater(REF), 2.5, 0.1, 0.0, 0, 0, 1, 0.0, 0), REF).score());
        assertEquals(base - 30, JobScore.score(run(REF, 1.0, JobScore.referenceWater(REF), 2.5, 0.1, 0.0, 0, 0, 0, 0.0, 1), REF).score());
        assertEquals(base - 20, JobScore.score(run(REF, 1.0, JobScore.referenceWater(REF), 2.5, 0.1, 0.0, 0, 0, 0, 20.0, 0), REF).score());
        assertEquals(base - 60, JobScore.score(run(REF, 1.0, JobScore.referenceWater(REF), 2.5, 0.1, 0.0, 0, 0, 0, 600.0, 0), REF).score());
        assertEquals(base - 75, JobScore.score(run(REF, 1.0, JobScore.referenceWater(REF), 2.5, 0.1, 0.75, 0, 0, 0, 0.0, 0), REF).score());
    }

    @Test
    void neverBelowZeroAndNoPointsForDoingNothing() {
        assertEquals(0, JobScore.score(run(REF, 1.0, 1.0, 9.0, 5.0, 9.0, 40, 10, 50, 600.0, 20), REF).score());
        JobStats.Summary idle = new JobStats.Summary(60.0, 0.0, 0.0, 0.0, 0.0, 0, 0.0, 0, 0, 0, 0.0, 0);
        assertEquals(0, JobScore.score(idle, REF).score());
        int half = JobScore.score(run(REF, 0.5, JobScore.referenceWater(REF), 2.5, 0.1, 0.0, 0, 0, 0, 0.0, 0), REF).score();
        assertEquals(500, half);
    }

    @Test
    void crashHurtsMoreThanAWallContact() {
        JobScore.Breakdown contact = JobScore.score(run(REF, 0.95, 30.0, 2.6, 0.3, 0.4, 1, 0, 0, 0.0, 0), REF);
        JobScore.Breakdown crash = JobScore.score(run(REF, 0.95, 30.0, 2.6, 0.3, 0.4, 0, 1, 0, 0.0, 0), REF);
        assertTrue(crash.score() < contact.score());
        assertTrue(contact.score() > 0 && contact.score() < JobScore.MAX);
    }
}
