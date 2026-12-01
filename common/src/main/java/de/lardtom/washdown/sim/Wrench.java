package de.lardtom.washdown.sim;

import org.joml.Quaterniondc;
import org.joml.Vector3d;
import org.joml.Vector3dc;

public final class Wrench {
    private final Vector3d force = new Vector3d();
    private final Vector3d torque = new Vector3d();
    private final Vector3d scratch = new Vector3d();
    private final Vector3d arm = new Vector3d();
    private Quaterniondc orientation;
    private Vector3dc center;

    void begin(Quaterniondc orientation, Vector3dc center) {
        this.orientation = orientation;
        this.center = center;
        this.force.zero();
        this.torque.zero();
    }

    public void addBody(FramePoint point, double fx, double fy, double fz) {
        this.torque.add(point.y() * fz - point.z() * fy, point.z() * fx - point.x() * fz, point.x() * fy - point.y() * fx);
        this.orientation.transform(this.scratch.set(fx, fy, fz));
        this.force.add(this.scratch);
    }

    public void addWorld(FramePoint point, double fx, double fy, double fz) {
        this.force.add(fx, fy, fz);
        this.orientation.transformInverse(this.scratch.set(fx, fy, fz));
        double bx = this.scratch.x;
        double by = this.scratch.y;
        double bz = this.scratch.z;
        this.torque.add(point.y() * bz - point.z() * by, point.z() * bx - point.x() * bz, point.x() * by - point.y() * bx);
    }

    public void addWorldAt(Vector3dc worldPoint, double fx, double fy, double fz) {
        this.orientation.transformInverse(this.arm.set(worldPoint).sub(this.center));
        this.addWorld(new FramePoint(this.arm.x, this.arm.y, this.arm.z), fx, fy, fz);
    }

    public void addCenter(double fx, double fy, double fz) {
        this.force.add(fx, fy, fz);
    }

    public void addTorque(double tx, double ty, double tz) {
        this.torque.add(tx, ty, tz);
    }

    public Vector3dc force() {
        return this.force;
    }

    public Vector3dc torque() {
        return this.torque;
    }
}
