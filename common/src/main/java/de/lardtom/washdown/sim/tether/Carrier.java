package de.lardtom.washdown.sim.tether;

import org.joml.Quaterniondc;
import org.joml.Vector3d;

public interface Carrier {
    Vector3d hangPoint(Vector3d out);

    Vector3d hangVelocity(Vector3d out);

    Quaterniondc orientation();

    double mass();

    double inverseMassAt(Vector3d direction);

    void applyForceAtHang(Vector3d force, double dt);

    static Carrier fixed(Vector3d point) {
        Vector3d anchor = new Vector3d(point);
        return new Carrier() {
            private final org.joml.Quaterniond identity = new org.joml.Quaterniond();

            @Override
            public Vector3d hangPoint(Vector3d out) {
                return out.set(anchor);
            }

            @Override
            public Vector3d hangVelocity(Vector3d out) {
                return out.zero();
            }

            @Override
            public Quaterniondc orientation() {
                return this.identity;
            }

            @Override
            public double mass() {
                return Double.POSITIVE_INFINITY;
            }

            @Override
            public double inverseMassAt(Vector3d direction) {
                return 0.0;
            }

            @Override
            public void applyForceAtHang(Vector3d force, double dt) {
            }
        };
    }
}
