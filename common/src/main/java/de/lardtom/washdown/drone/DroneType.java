package de.lardtom.washdown.drone;

import de.lardtom.washdown.sim.CopterSpec;

import java.util.function.Supplier;

public enum DroneType {
    WD4("wd4", CopterSpec::wd4, 1.2F, 0.6F, new FpvMount(0.0, 0.36, -0.175, 5.0F), 60.0);

    private final String id;
    private final Supplier<CopterSpec> spec;
    private final float width;
    private final float height;
    private final FpvMount fpv;
    private final double rotorRevsPerSecond;

    DroneType(String id, Supplier<CopterSpec> spec, float width, float height, FpvMount fpv, double rotorRevsPerSecond) {
        this.id = id;
        this.spec = spec;
        this.width = width;
        this.height = height;
        this.fpv = fpv;
        this.rotorRevsPerSecond = rotorRevsPerSecond;
    }

    public String id() {
        return this.id;
    }

    public CopterSpec spec() {
        return this.spec.get();
    }

    public float width() {
        return this.width;
    }

    public float height() {
        return this.height;
    }

    public FpvMount fpv() {
        return this.fpv;
    }

    public double rotorRevsPerSecond() {
        return this.rotorRevsPerSecond;
    }

    public record FpvMount(double x, double y, double z, float tilt) {
    }
}
