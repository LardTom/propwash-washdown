package de.lardtom.washdown.sim.water;

import de.lardtom.washdown.sim.CopterSim;
import de.lardtom.washdown.sim.CopterSpec;
import de.lardtom.washdown.sim.FramePoint;
import de.lardtom.washdown.sim.RotorSpec;
import org.joml.Vector3d;
import org.joml.Vector3dc;

import java.util.List;

public final class Downwash implements AirField {
    public static final double INFLOW_HEIGHT = 0.6;
    public static final double WAKE_LENGTH = 4.0;

    private final double[] cx;
    private final double[] cy;
    private final double[] cz;
    private final double[] induced;
    private final Vector3d axis = new Vector3d(0.0, 1.0, 0.0);
    private final Vector3d wind = new Vector3d();
    private final Vector3d scratch = new Vector3d();
    private double radius;
    private int count;

    public Downwash(int rotors) {
        this.cx = new double[rotors];
        this.cy = new double[rotors];
        this.cz = new double[rotors];
        this.induced = new double[rotors];
    }

    public static double inducedVelocity(double thrust, double diskArea) {
        return thrust <= 0.0 || diskArea <= 0.0 ? 0.0 : Math.sqrt(thrust / (2.0 * CopterSpec.AIR_DENSITY * diskArea));
    }

    public void update(CopterSim sim, Vector3dc windVelocity) {
        CopterSpec spec = sim.spec();
        List<RotorSpec> rotors = spec.rotors();
        this.count = Math.min(rotors.size(), this.cx.length);
        this.radius = spec.rotorDiameter() * 0.5;
        sim.orientation().transform(this.axis.set(0.0, 1.0, 0.0));
        this.wind.set(windVelocity);
        for (int i = 0; i < this.count; i++) {
            RotorSpec r = rotors.get(i);
            sim.pointWorld(new FramePoint(r.x(), r.y() - spec.comHeight(), r.z()), this.scratch);
            this.cx[i] = this.scratch.x;
            this.cy[i] = this.scratch.y;
            this.cz[i] = this.scratch.z;
            this.induced[i] = sim.armed() ? inducedVelocity(sim.rotorThrust(i), spec.diskArea()) : 0.0;
        }
    }

    public void clear(Vector3dc windVelocity) {
        this.count = 0;
        this.wind.set(windVelocity);
    }

    @Override
    public void velocity(double x, double y, double z, Vector3d out) {
        out.set(this.wind);
        for (int i = 0; i < this.count; i++) {
            double rx = x - this.cx[i];
            double ry = y - this.cy[i];
            double rz = z - this.cz[i];
            double along = rx * this.axis.x + ry * this.axis.y + rz * this.axis.z;
            double px = rx - along * this.axis.x;
            double py = ry - along * this.axis.y;
            double pz = rz - along * this.axis.z;
            if (px * px + py * py + pz * pz > this.radius * this.radius) {
                continue;
            }
            double v;
            if (along >= 0.0) {
                v = along < INFLOW_HEIGHT ? this.induced[i] * (1.0 - along / INFLOW_HEIGHT) : 0.0;
            } else {
                v = along > -WAKE_LENGTH ? 2.0 * this.induced[i] * (1.0 + along / WAKE_LENGTH * 0.5) : 0.0;
            }
            out.fma(-v, this.axis);
        }
    }
}
