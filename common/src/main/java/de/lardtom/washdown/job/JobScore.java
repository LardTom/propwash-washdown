package de.lardtom.washdown.job;

import de.lardtom.washdown.dirt.CleaningSpeed;
import de.lardtom.washdown.dirt.Removal;

public final class JobScore {
    public static final int MAX = 1000;
    public static final double COVER_POINTS = 300.0;
    public static final double TIME_POINTS = 250.0;
    public static final double WATER_POINTS = 150.0;
    public static final double DISTANCE_POINTS = 150.0;
    public static final double DRIFT_POINTS = 150.0;
    public static final double CONTACT_PENALTY = 25.0;
    public static final double CRASH_PENALTY = 150.0;
    public static final double STAGE_PENALTY = 15.0;
    public static final double ATTITUDE_PENALTY_PER_SECOND = 1.0;
    public static final double ATTITUDE_PENALTY_MAX = 60.0;
    public static final double LOOP_PENALTY = 30.0;
    public static final double DISTANCE_TARGET = 2.5;
    public static final double DISTANCE_BAND = 0.5;
    public static final double DISTANCE_FALLOFF = 1.5;
    public static final double SPREAD_GOOD = 0.25;
    public static final double SPREAD_FALLOFF = 0.75;
    public static final double DRIFT_FALLOFF = 1.5;
    public static final double BASE_SECONDS = 10.0;
    public static final double REFERENCE_FLOW = 16.0;

    public record Breakdown(int score, double cover, double time, double water, double distance, double drift, double penalties) {
    }

    private JobScore() {
    }

    public static double referenceSeconds(double cellSeconds, boolean chemical, int speedLevel) {
        double cleaning = Math.max(0.0, cellSeconds) * CleaningSpeed.factor(CleaningSpeed.REFERENCE);
        return BASE_SECONDS + CleaningSpeed.of(speedLevel).seconds(cleaning + (chemical ? Removal.DWELL_SECONDS : 0.0));
    }

    public static double referenceWater(double referenceSeconds) {
        return referenceSeconds * REFERENCE_FLOW / 60.0;
    }

    public static double distanceQuality(double mean, double spread, int samples) {
        if (samples <= 0) {
            return 0.0;
        }
        double off = Math.max(0.0, Math.abs(mean - DISTANCE_TARGET) - DISTANCE_BAND);
        double meanQuality = Math.clamp(1.0 - off / DISTANCE_FALLOFF, 0.0, 1.0);
        double spreadQuality = Math.clamp(1.0 - Math.max(0.0, spread - SPREAD_GOOD) / SPREAD_FALLOFF, 0.0, 1.0);
        return 0.5 * meanQuality + 0.5 * spreadQuality;
    }

    public static Breakdown score(JobStats.Summary s, double referenceSeconds) {
        double coverage = Math.clamp(s.coverage(), 0.0, 1.0);
        double timeQuality = s.seconds() <= 0.0 ? 0.0 : Math.clamp(referenceSeconds / s.seconds(), 0.0, 1.0);
        double waterQuality = s.water() <= 0.0 ? 0.0 : Math.clamp(referenceWater(referenceSeconds) / s.water(), 0.0, 1.0);
        double driftQuality = Math.clamp(1.0 - s.driftMax() / DRIFT_FALLOFF, 0.0, 1.0);
        double cover = COVER_POINTS * coverage;
        double time = coverage * TIME_POINTS * timeQuality;
        double water = coverage * WATER_POINTS * waterQuality;
        double distance = coverage * DISTANCE_POINTS * distanceQuality(s.distMean(), s.distStd(), s.distSamples());
        double drift = coverage * DRIFT_POINTS * (s.distSamples() > 0 ? driftQuality : 0.0);
        double penalties = CONTACT_PENALTY * s.contacts() + CRASH_PENALTY * s.crashes() + STAGE_PENALTY * s.stageChanges()
                + Math.min(ATTITUDE_PENALTY_MAX, ATTITUDE_PENALTY_PER_SECOND * s.attitudeSeconds()) + LOOP_PENALTY * s.loops();
        int score = (int) Math.round(Math.clamp(cover + time + water + distance + drift - penalties, 0.0, MAX));
        return new Breakdown(score, cover, time, water, distance, drift, penalties);
    }
}
