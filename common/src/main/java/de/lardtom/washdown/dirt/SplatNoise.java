package de.lardtom.washdown.dirt;

import net.minecraft.world.phys.Vec3;

public final class SplatNoise {
    public static final double MIN = 0.35;
    public static final double MAX = 1.35;
    private static final double SCALE = 1.7;

    private SplatNoise() {
    }

    public static double at(Vec3 point, long seed) {
        double low = value(point.x * SCALE, point.y * SCALE, point.z * SCALE, seed);
        double cell = hash01((long) Math.floor(point.x * 4.0), (long) Math.floor(point.y * 4.0), (long) Math.floor(point.z * 4.0), seed ^ 0x5DEECE66DL);
        return MIN + 0.75 * low + 0.25 * cell;
    }

    static double value(double x, double y, double z, long seed) {
        long x0 = (long) Math.floor(x);
        long y0 = (long) Math.floor(y);
        long z0 = (long) Math.floor(z);
        double fx = fade(x - x0);
        double fy = fade(y - y0);
        double fz = fade(z - z0);
        double c000 = hash01(x0, y0, z0, seed);
        double c100 = hash01(x0 + 1, y0, z0, seed);
        double c010 = hash01(x0, y0 + 1, z0, seed);
        double c110 = hash01(x0 + 1, y0 + 1, z0, seed);
        double c001 = hash01(x0, y0, z0 + 1, seed);
        double c101 = hash01(x0 + 1, y0, z0 + 1, seed);
        double c011 = hash01(x0, y0 + 1, z0 + 1, seed);
        double c111 = hash01(x0 + 1, y0 + 1, z0 + 1, seed);
        double x00 = lerp(c000, c100, fx);
        double x10 = lerp(c010, c110, fx);
        double x01 = lerp(c001, c101, fx);
        double x11 = lerp(c011, c111, fx);
        return lerp(lerp(x00, x10, fy), lerp(x01, x11, fy), fz);
    }

    static double hash01(long x, long y, long z, long seed) {
        long h = seed ^ x * 0x9E3779B97F4A7C15L ^ y * 0xC2B2AE3D27D4EB4FL ^ z * 0x165667B19E3779F9L;
        h ^= h >>> 33;
        h *= 0xFF51AFD7ED558CCDL;
        h ^= h >>> 33;
        h *= 0xC4CEB9FE1A85EC53L;
        h ^= h >>> 33;
        return (h >>> 11) * 0x1.0p-53;
    }

    private static double fade(double t) {
        return t * t * (3.0 - 2.0 * t);
    }

    private static double lerp(double a, double b, double t) {
        return a + (b - a) * t;
    }
}
