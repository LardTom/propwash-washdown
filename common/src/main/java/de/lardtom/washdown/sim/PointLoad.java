package de.lardtom.washdown.sim;

import org.joml.Vector3d;

public final class PointLoad implements ExternalLoad {
    private final FramePoint point;
    private final boolean bodyFrame;
    private final Vector3d force = new Vector3d();

    private PointLoad(FramePoint point, boolean bodyFrame) {
        this.point = point;
        this.bodyFrame = bodyFrame;
    }

    public static PointLoad body(FramePoint point) {
        return new PointLoad(point, true);
    }

    public static PointLoad world(FramePoint point) {
        return new PointLoad(point, false);
    }

    public PointLoad set(double x, double y, double z) {
        this.force.set(x, y, z);
        return this;
    }

    public PointLoad off() {
        this.force.zero();
        return this;
    }

    public FramePoint point() {
        return this.point;
    }

    public boolean bodyFrame() {
        return this.bodyFrame;
    }

    public Vector3d force() {
        return this.force;
    }

    @Override
    public void apply(CopterSim sim, double h, Wrench out) {
        if (this.bodyFrame) {
            out.addBody(this.point, this.force.x, this.force.y, this.force.z);
        } else {
            out.addWorld(this.point, this.force.x, this.force.y, this.force.z);
        }
    }
}
