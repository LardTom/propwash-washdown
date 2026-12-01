package de.lardtom.washdown.sim.water;

public enum Nozzle {
    ROTOR(7.0, 0.0, 2.2, 0.25, 0.035, 0.03, 0.06),
    POINT(0.4, 0.0, 2.6, 0.22, 0.025, 0.01, 0.025),
    FAN_25(0.8, 12.5, 1.0, 0.6, 0.05, 0.03, 0.08),
    FAN_40(0.8, 20.0, 0.7, 0.7, 0.06, 0.03, 0.10);

    private final double coneDeg;
    private final double fanDeg;
    private final double breakup;
    private final double dropletDrag;
    private final double scatter;
    private final double spot;
    private final double spread;

    Nozzle(double coneDeg, double fanDeg, double breakup, double dropletDrag, double scatter, double spot, double spread) {
        this.coneDeg = coneDeg;
        this.fanDeg = fanDeg;
        this.breakup = breakup;
        this.dropletDrag = dropletDrag;
        this.scatter = scatter;
        this.spot = spot;
        this.spread = spread;
    }

    public double coneDeg() {
        return this.coneDeg;
    }

    public double fanDeg() {
        return this.fanDeg;
    }

    public double breakup() {
        return this.breakup;
    }

    public double dropletDrag() {
        return this.dropletDrag;
    }

    public double scatter() {
        return this.scatter;
    }

    public double spot() {
        return this.spot;
    }

    public double spread() {
        return this.spread;
    }

    public double axialShare() {
        double half = Math.toRadians(this.fanDeg);
        double fan = half < 1.0e-9 ? 1.0 : Math.sin(half) / half;
        return fan * Math.cos(Math.toRadians(this.coneDeg));
    }

    public static Nozzle byId(int id) {
        Nozzle[] all = values();
        return id >= 0 && id < all.length ? all[id] : ROTOR;
    }
}
