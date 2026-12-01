package de.lardtom.washdown.sim.water;

public enum SprayMode {
    OFF(0.0, 0.0),
    FOAM(15.0, 25.0),
    RINSE(21.0, 120.0),
    HIGH(30.0, 150.0);

    private final double flow;
    private final double bar;

    SprayMode(double flow, double bar) {
        this.flow = flow;
        this.bar = bar;
    }

    public double flow() {
        return this.flow;
    }

    public double bar() {
        return this.bar;
    }

    public boolean active() {
        return this != OFF;
    }

    public static SprayMode of(SprayStage stage, boolean foam) {
        if (stage == SprayStage.OFF) {
            return OFF;
        }
        if (foam) {
            return FOAM;
        }
        return stage == SprayStage.HIGH ? HIGH : RINSE;
    }
}
