package de.lardtom.washdown.dirt;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

public final class Splat {
    public static final double ON_PLANE = 0.06;
    public static final double WRAP_SHARE = 0.6;
    public static final double MAX_RADIUS = 2.0;
    private static final Direction[] DIRECTIONS = Direction.values();

    private Splat() {
    }

    public static int apply(DirtMap map, DirtSurface surface, Vec3 point, Direction hitFace, DirtKind kind, double radius, int amount, long seed) {
        if (amount <= 0 || !(radius > 0.0) || !Double.isFinite(radius) || point == null || hitFace == null || kind == null
                || !Double.isFinite(point.x) || !Double.isFinite(point.y) || !Double.isFinite(point.z) || Math.abs(point.x) > 3.1e7 || Math.abs(point.y) > 1.0e5 || Math.abs(point.z) > 3.1e7) {
            return 0;
        }
        radius = Math.min(radius, MAX_RADIUS);
        amount = Math.min(amount, DirtFace.MAX_AMOUNT);
        int reach = (int) Math.ceil(radius) + 1;
        BlockPos center = BlockPos.containing(point);
        Vec3 hitNormal = normal(hitFace);
        int cells = 0;
        for (int dx = -reach; dx <= reach; dx++) {
            for (int dy = -reach; dy <= reach; dy++) {
                for (int dz = -reach; dz <= reach; dz++) {
                    BlockPos pos = center.offset(dx, dy, dz);
                    double bx = Math.max(pos.getX(), Math.min(point.x, pos.getX() + 1.0)) - point.x;
                    double by = Math.max(pos.getY(), Math.min(point.y, pos.getY() + 1.0)) - point.y;
                    double bz = Math.max(pos.getZ(), Math.min(point.z, pos.getZ() + 1.0)) - point.z;
                    if (bx * bx + by * by + bz * bz > radius * radius) {
                        continue;
                    }
                    for (Direction dir : DIRECTIONS) {
                        cells += face(map, surface, pos, dir, point, hitNormal, kind, radius, amount, seed);
                    }
                }
            }
        }
        return cells;
    }

    private static int face(DirtMap map, DirtSurface surface, BlockPos pos, Direction dir, Vec3 point, Vec3 hitNormal, DirtKind kind, double radius,
                            int amount, long seed) {
        FaceCells cells = surface.cells(pos, dir);
        if (!cells.any()) {
            return 0;
        }
        Vec3 n = normal(dir);
        double facing = n.dot(hitNormal);
        DirtFace face = null;
        int changed = 0;
        for (int i = 0; i < DirtFace.CELLS; i++) {
            if (!cells.valid(i)) {
                continue;
            }
            Vec3 c = FaceAxes.cellPoint(pos, dir, i, cells.depth(i));
            double behind = -point.subtract(c).dot(n);
            if (behind > ON_PLANE && (Math.abs(facing) > 0.5 || behind > radius * WRAP_SHARE)) {
                continue;
            }
            double dist = c.distanceTo(point) + Math.max(0.0, behind);
            if (dist >= radius) {
                continue;
            }
            double t = dist / radius;
            double fall = t < 0.45 ? 1.0 : 1.0 - smooth((t - 0.45) / 0.55);
            int add = (int) Math.round(amount * fall * SplatNoise.at(c, seed));
            if (add < 1) {
                continue;
            }
            if (face == null) {
                face = map.getOrCreate(pos, dir);
            }
            merge(face, i, kind, add);
            changed++;
        }
        if (changed > 0) {
            map.changed(pos, dir);
        }
        return changed;
    }

    public static void merge(DirtFace face, int index, DirtKind kind, int add) {
        int old = face.amount(index);
        if (old == 0) {
            face.set(index, kind, Math.min(DirtFace.MAX_AMOUNT, add));
            return;
        }
        DirtKind oldKind = face.kind(index);
        if (oldKind == kind) {
            face.set(index, kind, Math.min(DirtFace.MAX_AMOUNT, old + add));
        } else if (add >= old) {
            face.set(index, kind, Math.min(DirtFace.MAX_AMOUNT, add + old / 2));
        } else {
            face.set(index, oldKind, Math.min(DirtFace.MAX_AMOUNT, old + add / 2));
        }
    }

    public static Vec3 normal(Direction dir) {
        return new Vec3(dir.getStepX(), dir.getStepY(), dir.getStepZ());
    }

    private static double smooth(double t) {
        double x = Math.clamp(t, 0.0, 1.0);
        return x * x * (3.0 - 2.0 * x);
    }
}
