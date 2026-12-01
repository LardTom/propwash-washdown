package de.lardtom.washdown.sim;

import java.util.Random;

public final class Gps {
    public static final int SATS_MAX = 20;
    public static final int SATS_LOST = 6;
    public static final int SATS_REGAIN = 8;
    public static final int SATS_WEAK = 10;
    public static final double REGAIN_SECONDS = 3.0;
    public static final double SKY_SECONDS = 1.0;
    public static final double DRIFT_SECONDS = 20.0;
    public static final double FILTER_SECONDS = 2.0;
    public static final double CLEAR_SIGMA = 0.3;
    public static final double SHADOW_SIGMA = 2.0;

    private double sky = 1.0;
    private double walkX;
    private double walkZ;
    private double errorX;
    private double errorZ;
    private boolean lost;
    private double stable;

    public void reset(double skyView) {
        this.sky = clamp01(skyView);
        this.walkX = 0.0;
        this.walkZ = 0.0;
        this.errorX = 0.0;
        this.errorZ = 0.0;
        this.stable = 0.0;
        this.lost = this.satellites() < SATS_LOST;
    }

    public void update(double skyView, double dt, Random random) {
        this.sky += (clamp01(skyView) - this.sky) * (1.0 - Math.exp(-dt / SKY_SECONDS));
        double tau = DRIFT_SECONDS * (0.25 + 0.75 * this.sky);
        double a = Math.exp(-dt / tau);
        double b = this.sigma() * Math.sqrt(1.0 - a * a);
        this.walkX = this.walkX * a + b * random.nextGaussian();
        this.walkZ = this.walkZ * a + b * random.nextGaussian();
        double smooth = 1.0 - Math.exp(-dt / FILTER_SECONDS);
        this.errorX += (this.walkX - this.errorX) * smooth;
        this.errorZ += (this.walkZ - this.errorZ) * smooth;
        int sats = this.satellites();
        if (!this.lost) {
            if (sats < SATS_LOST) {
                this.lost = true;
                this.stable = 0.0;
            }
        } else {
            this.stable = sats >= SATS_REGAIN ? this.stable + dt : 0.0;
            if (this.stable >= REGAIN_SECONDS) {
                this.lost = false;
                this.stable = 0.0;
            }
        }
    }

    public void forceLost() {
        this.lost = true;
        this.stable = 0.0;
    }

    public double sigma() {
        double shade = 1.0 - this.sky;
        return CLEAR_SIGMA + SHADOW_SIGMA * shade * shade;
    }

    public int satellites() {
        return (int) Math.round(SATS_MAX * this.sky);
    }

    public boolean lost() {
        return this.lost;
    }

    public boolean weak() {
        return !this.lost && this.satellites() < SATS_WEAK;
    }

    public double sky() {
        return this.sky;
    }

    public double errorX() {
        return this.errorX;
    }

    public double errorZ() {
        return this.errorZ;
    }

    public double regainProgress() {
        return this.lost ? Math.min(1.0, this.stable / REGAIN_SECONDS) : 1.0;
    }

    private static double clamp01(double v) {
        return Double.isFinite(v) ? Math.max(0.0, Math.min(1.0, v)) : 1.0;
    }
}
