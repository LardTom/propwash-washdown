package de.lardtom.washdown.dirt;

import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;

import java.util.Arrays;
import java.util.List;

public final class FaceCells {
    private static final double EDGE = 1.0e-4;
    public static final FaceCells NONE = new FaceCells(filled(Float.NaN), new float[DirtFace.CELLS * 4]);
    public static final FaceCells[] FULL = new FaceCells[6];

    static {
        for (Direction dir : Direction.values()) {
            FULL[dir.ordinal()] = full(FaceAxes.boundary(dir));
        }
    }

    private final float[] depth;
    private final float[] rect;
    private final int valid;

    private FaceCells(float[] depth, float[] rect) {
        this.depth = depth;
        this.rect = rect;
        int count = 0;
        for (float d : depth) {
            if (!Float.isNaN(d)) {
                count++;
            }
        }
        this.valid = count;
    }

    public static FaceCells full(float depth) {
        float[] rect = new float[DirtFace.CELLS * 4];
        for (int i = 0; i < DirtFace.CELLS; i++) {
            rect[i * 4] = DirtFace.col(i) / (float) DirtFace.SIDE;
            rect[i * 4 + 1] = (DirtFace.col(i) + 1) / (float) DirtFace.SIDE;
            rect[i * 4 + 2] = DirtFace.row(i) / (float) DirtFace.SIDE;
            rect[i * 4 + 3] = (DirtFace.row(i) + 1) / (float) DirtFace.SIDE;
        }
        return new FaceCells(filled(depth), rect);
    }

    public static FaceCells of(List<AABB> boxes, Direction dir) {
        if (boxes.isEmpty()) {
            return NONE;
        }
        float[] depth = filled(Float.NaN);
        float[] rect = new float[DirtFace.CELLS * 4];
        Direction.Axis axis = dir.getAxis();
        Direction.Axis uAxis = FaceAxes.uAxis(dir);
        Direction.Axis vAxis = FaceAxes.vAxis(dir);
        boolean positive = FaceAxes.positive(dir);
        for (AABB box : boxes) {
            double surface = positive ? box.max(axis) : box.min(axis);
            double u0 = box.min(uAxis);
            double u1 = box.max(uAxis);
            double v0 = box.min(vAxis);
            double v1 = box.max(vAxis);
            for (int i = 0; i < DirtFace.CELLS; i++) {
                double uc = FaceAxes.cellCenter(DirtFace.col(i));
                double vc = FaceAxes.cellCenter(DirtFace.row(i));
                if (uc < u0 - EDGE || uc > u1 + EDGE || vc < v0 - EDGE || vc > v1 + EDGE) {
                    continue;
                }
                float current = depth[i];
                if (!Float.isNaN(current) && (positive ? surface <= current : surface >= current)) {
                    continue;
                }
                depth[i] = (float) surface;
                int col = DirtFace.col(i);
                int row = DirtFace.row(i);
                rect[i * 4] = (float) Math.max(u0, col / (double) DirtFace.SIDE);
                rect[i * 4 + 1] = (float) Math.min(u1, (col + 1) / (double) DirtFace.SIDE);
                rect[i * 4 + 2] = (float) Math.max(v0, row / (double) DirtFace.SIDE);
                rect[i * 4 + 3] = (float) Math.min(v1, (row + 1) / (double) DirtFace.SIDE);
            }
        }
        return new FaceCells(depth, rect);
    }

    public FaceCells coveredBy(FaceCells neighbor, Direction dir) {
        if (!this.any() || !neighbor.any()) {
            return this;
        }
        Direction opposite = dir.getOpposite();
        boolean[] covered = new boolean[DirtFace.CELLS];
        boolean anyCovered = false;
        for (int i = 0; i < DirtFace.CELLS; i++) {
            if (this.atBoundary(i, dir) && neighbor.atBoundary(i, opposite)) {
                covered[i] = true;
                anyCovered = true;
            }
        }
        return anyCovered ? this.without(covered) : this;
    }

    public FaceCells without(boolean[] covered) {
        float[] depth = this.depth.clone();
        boolean changed = false;
        for (int i = 0; i < DirtFace.CELLS; i++) {
            if (covered[i] && !Float.isNaN(depth[i])) {
                depth[i] = Float.NaN;
                changed = true;
            }
        }
        return changed ? new FaceCells(depth, this.rect) : this;
    }

    public boolean valid(int index) {
        return !Float.isNaN(this.depth[index]);
    }

    public float depth(int index) {
        return this.depth[index];
    }

    public int validCount() {
        return this.valid;
    }

    public boolean any() {
        return this.valid > 0;
    }

    public boolean atBoundary(int index, Direction dir) {
        return this.valid(index) && Math.abs(this.depth[index] - FaceAxes.boundary(dir)) < EDGE;
    }

    public float u0(int index) {
        return this.rect[index * 4];
    }

    public float u1(int index) {
        return this.rect[index * 4 + 1];
    }

    public float v0(int index) {
        return this.rect[index * 4 + 2];
    }

    public float v1(int index) {
        return this.rect[index * 4 + 3];
    }

    public boolean fullCell(int index) {
        int col = DirtFace.col(index);
        int row = DirtFace.row(index);
        return Math.abs(this.u0(index) - col / (float) DirtFace.SIDE) < EDGE && Math.abs(this.u1(index) - (col + 1) / (float) DirtFace.SIDE) < EDGE
                && Math.abs(this.v0(index) - row / (float) DirtFace.SIDE) < EDGE && Math.abs(this.v1(index) - (row + 1) / (float) DirtFace.SIDE) < EDGE;
    }

    public boolean flatAndFull() {
        if (this.valid != DirtFace.CELLS) {
            return false;
        }
        float first = this.depth[0];
        for (int i = 0; i < DirtFace.CELLS; i++) {
            if (Math.abs(this.depth[i] - first) > EDGE || !this.fullCell(i)) {
                return false;
            }
        }
        return true;
    }

    private static float[] filled(float value) {
        float[] out = new float[DirtFace.CELLS];
        Arrays.fill(out, value);
        return out;
    }
}
