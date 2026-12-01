package de.lardtom.washdown.sim.water;

public final class SprayValve {
    public static final double RAMP_SECONDS = 0.6;
    public static final double SURGE = 0.6;
    public static final double SURGE_SECONDS = 0.08;
    public static final double CLOSE_SECONDS = 0.08;
    public static final double DRY_SECONDS = 0.25;

    private SprayMode mode = SprayMode.OFF;
    private double bar;
    private double flow;
    private double surge;
    private double refBar;
    private double refFlow;
    private double recoil;

    public void update(SprayMode wanted, WaterPhysics.Flow target, boolean water, boolean softStart, double share, double dt) {
        boolean opening = wanted.active() && water && target.bar() > 0.0;
        if (wanted != this.mode) {
            if (opening && !softStart && target.bar() > this.bar) {
                this.surge = SURGE;
            }
            this.mode = wanted;
        }
        if (opening) {
            this.refBar = target.bar();
            this.refFlow = target.litersPerMinute();
            if (softStart) {
                this.surge = 0.0;
                double rate = this.refBar / RAMP_SECONDS;
                if (this.bar < this.refBar) {
                    this.bar = Math.min(this.refBar, this.bar + rate * dt);
                } else {
                    this.bar = this.refBar + (this.bar - this.refBar) * Math.exp(-dt / CLOSE_SECONDS);
                }
            } else {
                this.surge *= Math.exp(-dt / SURGE_SECONDS);
                this.bar = this.refBar * (1.0 + this.surge);
            }
        } else {
            this.surge = 0.0;
            double tau = wanted.active() ? DRY_SECONDS : CLOSE_SECONDS;
            this.bar *= Math.exp(-dt / tau);
            if (this.bar < 0.05) {
                this.bar = 0.0;
            }
        }
        this.flow = this.refBar > 0.0 && this.bar > 0.0 ? this.refFlow * Math.sqrt(this.bar / this.refBar) : 0.0;
        this.recoil = WaterPhysics.recoil(this.flow, this.bar) * share;
    }

    public void reset() {
        this.mode = SprayMode.OFF;
        this.bar = 0.0;
        this.flow = 0.0;
        this.surge = 0.0;
        this.recoil = 0.0;
    }

    public SprayMode mode() {
        return this.mode;
    }

    public double bar() {
        return this.bar;
    }

    public double flow() {
        return this.flow;
    }

    public double recoil() {
        return this.recoil;
    }

    public boolean spraying() {
        return this.bar > 0.5 && this.flow > 0.05;
    }
}
