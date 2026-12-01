package de.lardtom.washdown.sim.tether;

import org.joml.Vector3d;

import java.util.Arrays;

public final class Obstacles {
    public static final Obstacles NONE = new Obstacles(new double[0]);
    private static final double EPS = 1.0e-7;

    private final double[] boxes;
    private final int count;

    private Obstacles(double[] boxes) {
        this.boxes = boxes;
        this.count = boxes.length / 6;
    }

    public static Obstacles of(double[] flat, int boxCount) {
        return new Obstacles(Arrays.copyOf(flat, boxCount * 6));
    }

    public static Obstacles floor(double y) {
        return new Obstacles(new double[]{-1.0e6, y - 100.0, -1.0e6, 1.0e6, y, 1.0e6});
    }

    public int count() {
        return this.count;
    }

    public boolean sweep(double[] box, Vector3d motion, boolean[] blocked) {
        double[] b = box.clone();
        blocked[0] = false;
        blocked[1] = false;
        blocked[2] = false;
        double dy = this.axis(b, 1, motion.y);
        blocked[1] = Math.abs(dy - motion.y) > EPS;
        b[1] += dy;
        b[4] += dy;
        double dx = this.axis(b, 0, motion.x);
        blocked[0] = Math.abs(dx - motion.x) > EPS;
        b[0] += dx;
        b[3] += dx;
        double dz = this.axis(b, 2, motion.z);
        blocked[2] = Math.abs(dz - motion.z) > EPS;
        motion.set(dx, dy, dz);
        return blocked[0] || blocked[1] || blocked[2];
    }

    public boolean overlaps(double[] box) {
        for (int i = 0; i < this.count; i++) {
            int o = i * 6;
            if (box[0] < this.boxes[o + 3] - EPS && box[3] > this.boxes[o] + EPS && box[1] < this.boxes[o + 4] - EPS
                    && box[4] > this.boxes[o + 1] + EPS && box[2] < this.boxes[o + 5] - EPS && box[5] > this.boxes[o + 2] + EPS) {
                return true;
            }
        }
        return false;
    }

    private double axis(double[] b, int axis, double move) {
        if (move == 0.0 || this.count == 0) {
            return move;
        }
        int a1 = (axis + 1) % 3;
        int a2 = (axis + 2) % 3;
        double allowed = move;
        for (int i = 0; i < this.count; i++) {
            int o = i * 6;
            if (b[a1] >= this.boxes[o + a1 + 3] - EPS || b[a1 + 3] <= this.boxes[o + a1] + EPS) {
                continue;
            }
            if (b[a2] >= this.boxes[o + a2 + 3] - EPS || b[a2 + 3] <= this.boxes[o + a2] + EPS) {
                continue;
            }
            if (allowed > 0.0 && b[axis + 3] <= this.boxes[o + axis] + EPS) {
                allowed = Math.min(allowed, Math.max(0.0, this.boxes[o + axis] - b[axis + 3]));
            } else if (allowed < 0.0 && b[axis] >= this.boxes[o + axis + 3] - EPS) {
                allowed = Math.max(allowed, Math.min(0.0, this.boxes[o + axis + 3] - b[axis]));
            }
        }
        return allowed;
    }
}
