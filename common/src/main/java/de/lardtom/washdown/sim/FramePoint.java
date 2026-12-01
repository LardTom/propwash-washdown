package de.lardtom.washdown.sim;

import org.joml.Vector3d;

public record FramePoint(double x, double y, double z) {
    public static final FramePoint CENTER = new FramePoint(0.0, 0.0, 0.0);

    public Vector3d toVector(Vector3d out) {
        return out.set(this.x, this.y, this.z);
    }
}
