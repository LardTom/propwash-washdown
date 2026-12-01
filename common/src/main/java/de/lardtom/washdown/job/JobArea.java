package de.lardtom.washdown.job;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

import java.util.Locale;

public record JobArea(BlockPos min, BlockPos max) {
    public static final int MAX_SIDE = 64;

    public static JobArea of(BlockPos a, BlockPos b) {
        return new JobArea(new BlockPos(Math.min(a.getX(), b.getX()), Math.min(a.getY(), b.getY()), Math.min(a.getZ(), b.getZ())),
                new BlockPos(Math.max(a.getX(), b.getX()), Math.max(a.getY(), b.getY()), Math.max(a.getZ(), b.getZ())));
    }

    public int sizeX() {
        return this.max.getX() - this.min.getX() + 1;
    }

    public int sizeY() {
        return this.max.getY() - this.min.getY() + 1;
    }

    public int sizeZ() {
        return this.max.getZ() - this.min.getZ() + 1;
    }

    public static boolean flatLayer(int sizeX, int sizeY, int sizeZ) {
        return sizeY == 1 && Math.max(sizeX, sizeZ) > 1;
    }

    public boolean flatLayer() {
        return flatLayer(this.sizeX(), this.sizeY(), this.sizeZ());
    }

    public boolean withinLimit() {
        return this.sizeX() <= MAX_SIDE && this.sizeY() <= MAX_SIDE && this.sizeZ() <= MAX_SIDE;
    }

    public boolean contains(BlockPos pos) {
        return pos.getX() >= this.min.getX() && pos.getX() <= this.max.getX() && pos.getY() >= this.min.getY() && pos.getY() <= this.max.getY()
                && pos.getZ() >= this.min.getZ() && pos.getZ() <= this.max.getZ();
    }

    public double distanceTo(Vec3 point) {
        double dx = Math.max(0.0, Math.max(this.min.getX() - point.x, point.x - (this.max.getX() + 1.0)));
        double dy = Math.max(0.0, Math.max(this.min.getY() - point.y, point.y - (this.max.getY() + 1.0)));
        double dz = Math.max(0.0, Math.max(this.min.getZ() - point.z, point.z - (this.max.getZ() + 1.0)));
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    public Vec3 center() {
        return new Vec3((this.min.getX() + this.max.getX() + 1.0) / 2.0, (this.min.getY() + this.max.getY() + 1.0) / 2.0,
                (this.min.getZ() + this.max.getZ() + 1.0) / 2.0);
    }

    public String size() {
        return String.format(Locale.ROOT, "%d x %d x %d", this.sizeX(), this.sizeY(), this.sizeZ());
    }
}
