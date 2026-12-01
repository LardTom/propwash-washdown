package de.lardtom.washdown.job;

public final class JobStats {
    public static final double TICK = 0.05;
    public static final double NEAR_WALL = 3.0;
    public static final int CONTACT_REARM_TICKS = 10;
    public static final int LOOP_REARM_TICKS = 20;
    public static final int CRASH_MERGE_TICKS = 20;
    public static final double CRASH_TILT = 45.0;
    public static final double CRASH_REARM_TILT = 35.0;
    public static final int TILT_REARM_TICKS = 40;

    public record Summary(double seconds, double coverage, double water, double distMean, double distStd, int distSamples, double driftMax,
                          int contacts, int crashes, int stageChanges, double attitudeSeconds, int loops) {
    }

    private int ticks;
    private int attitudeTicks;
    private int contacts;
    private int crashes;
    private int stageChanges;
    private int loops;
    private double water;
    private double distSum;
    private double distSquares;
    private int distSamples;
    private double driftMax;
    private boolean bursting;
    private double anchorX;
    private double anchorZ;
    private int contactFree = CONTACT_REARM_TICKS;
    private int loopFree = LOOP_REARM_TICKS;
    private int lastCrash = -CRASH_MERGE_TICKS;
    private boolean tipped;
    private int levelTicks;

    public void tick(boolean attitude) {
        this.ticks++;
        if (attitude) {
            this.attitudeTicks++;
        }
    }

    public void water(double liters) {
        if (Double.isFinite(liters) && liters > 0.0) {
            this.water += liters;
        }
    }

    public void distance(double meters) {
        if (!Double.isFinite(meters) || meters < 0.0) {
            return;
        }
        this.distSum += meters;
        this.distSquares += meters * meters;
        this.distSamples++;
    }

    public void spray(boolean spraying, double x, double z, double axisX, double axisZ) {
        if (!spraying) {
            this.bursting = false;
            return;
        }
        if (!this.bursting) {
            this.bursting = true;
            this.anchorX = x;
            this.anchorZ = z;
            return;
        }
        double length = Math.hypot(axisX, axisZ);
        if (length < 1.0e-6) {
            return;
        }
        double along = ((x - this.anchorX) * axisX + (z - this.anchorZ) * axisZ) / length;
        this.driftMax = Math.max(this.driftMax, Math.abs(along));
    }

    public boolean contact(boolean touching) {
        boolean fresh = false;
        if (touching) {
            if (this.contactFree >= CONTACT_REARM_TICKS) {
                this.contacts++;
                fresh = true;
            }
            this.contactFree = 0;
        } else if (this.contactFree < CONTACT_REARM_TICKS) {
            this.contactFree++;
        }
        return fresh;
    }

    public void loop(boolean now) {
        if (now) {
            if (this.loopFree >= LOOP_REARM_TICKS) {
                this.loops++;
            }
            this.loopFree = 0;
        } else if (this.loopFree < LOOP_REARM_TICKS) {
            this.loopFree++;
        }
    }

    public void tilt(double degrees) {
        if (degrees >= CRASH_TILT) {
            if (!this.tipped) {
                this.tipped = true;
                this.crash();
            }
            this.levelTicks = 0;
        } else if (degrees < CRASH_REARM_TILT && this.tipped && ++this.levelTicks >= TILT_REARM_TICKS) {
            this.tipped = false;
        }
    }

    public void crash() {
        if (this.ticks - this.lastCrash >= CRASH_MERGE_TICKS) {
            this.crashes++;
            this.lastCrash = this.ticks;
        }
    }

    public void stageChange(double wallDistance) {
        if (Double.isFinite(wallDistance) && wallDistance < NEAR_WALL) {
            this.stageChanges++;
        }
    }

    public int ticks() {
        return this.ticks;
    }

    public double seconds() {
        return this.ticks * TICK;
    }

    public double distMean() {
        return this.distSamples == 0 ? 0.0 : this.distSum / this.distSamples;
    }

    public double distStd() {
        if (this.distSamples < 2) {
            return 0.0;
        }
        double mean = this.distMean();
        return Math.sqrt(Math.max(0.0, this.distSquares / this.distSamples - mean * mean));
    }

    public Summary summary(double coverage) {
        return new Summary(this.seconds(), Math.clamp(coverage, 0.0, 1.0), this.water, this.distMean(), this.distStd(), this.distSamples, this.driftMax,
                this.contacts, this.crashes, this.stageChanges, this.attitudeTicks * TICK, this.loops);
    }
}
