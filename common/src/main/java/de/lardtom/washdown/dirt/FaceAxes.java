package de.lardtom.washdown.dirt;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

public final class FaceAxes {
    private FaceAxes() {
    }

    public static Direction.Axis uAxis(Direction dir) {
        return switch (dir.getAxis()) {
            case X -> Direction.Axis.Z;
            case Y, Z -> Direction.Axis.X;
        };
    }

    public static Direction.Axis vAxis(Direction dir) {
        return switch (dir.getAxis()) {
            case X, Z -> Direction.Axis.Y;
            case Y -> Direction.Axis.Z;
        };
    }

    public static boolean vertical(Direction dir) {
        return dir.getAxis().isHorizontal();
    }

    public static boolean positive(Direction dir) {
        return dir.getAxisDirection() == Direction.AxisDirection.POSITIVE;
    }

    public static float boundary(Direction dir) {
        return positive(dir) ? 1.0F : 0.0F;
    }

    public static double cellCenter(int index) {
        return (index + 0.5) / DirtFace.SIDE;
    }

    public static double u(Vec3 point, Direction dir) {
        return uAxis(dir).choose(point.x, point.y, point.z);
    }

    public static double v(Vec3 point, Direction dir) {
        return vAxis(dir).choose(point.x, point.y, point.z);
    }

    public static double along(Vec3 point, Direction dir) {
        return dir.getAxis().choose(point.x, point.y, point.z);
    }

    public static int blockU(BlockPos pos, Direction dir) {
        return uAxis(dir).choose(pos.getX(), pos.getY(), pos.getZ());
    }

    public static int blockV(BlockPos pos, Direction dir) {
        return vAxis(dir).choose(pos.getX(), pos.getY(), pos.getZ());
    }

    public static int blockAlong(BlockPos pos, Direction dir) {
        return dir.getAxis().choose(pos.getX(), pos.getY(), pos.getZ());
    }

    public static BlockPos at(Direction dir, int along, int u, int v) {
        int[] xyz = new int[3];
        xyz[dir.getAxis().ordinal()] = along;
        xyz[uAxis(dir).ordinal()] = u;
        xyz[vAxis(dir).ordinal()] = v;
        return new BlockPos(xyz[0], xyz[1], xyz[2]);
    }

    public static Vec3 cellPoint(BlockPos pos, Direction dir, int index, float depth) {
        double[] xyz = new double[3];
        xyz[dir.getAxis().ordinal()] = blockAlong(pos, dir) + depth;
        xyz[uAxis(dir).ordinal()] = blockU(pos, dir) + cellCenter(DirtFace.col(index));
        xyz[vAxis(dir).ordinal()] = blockV(pos, dir) + cellCenter(DirtFace.row(index));
        return new Vec3(xyz[0], xyz[1], xyz[2]);
    }

    public static int cellAt(Vec3 point, BlockPos pos, Direction dir) {
        int col = Math.clamp((int) Math.floor((u(point, dir) - blockU(pos, dir)) * DirtFace.SIDE), 0, DirtFace.SIDE - 1);
        int row = Math.clamp((int) Math.floor((v(point, dir) - blockV(pos, dir)) * DirtFace.SIDE), 0, DirtFace.SIDE - 1);
        return DirtFace.index(col, row);
    }
}
