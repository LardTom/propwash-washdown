package de.lardtom.washdown.water;

import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

public final class HitFilter {
    public static final int MAX_PER_PACKET = 64;
    public static final int MAX_PER_TICK = 96;
    public static final double MAX_RANGE = 12.0;
    public static final double MAX_OFFSET = 1.5;
    public static final double MAX_RADIUS = 0.5;
    public static final double BAR_MARGIN = 1.1;
    public static final double MIN_BAR = 1.0;
    public static final double BUDGET_SECONDS = 2.0;

    private long tick = Long.MIN_VALUE;
    private int acceptedThisTick;
    private double budget;
    private int rejected;

    public void refill(double kilograms, double cap) {
        if (Double.isFinite(kilograms) && kilograms > 0.0) {
            this.budget = Math.min(Math.max(0.0, cap), this.budget + kilograms);
        }
    }

    public double budget() {
        return this.budget;
    }

    public int rejected() {
        return this.rejected;
    }

    public List<JetHit> filter(long gameTick, List<JetHit> hits, Vec3 nozzle, double maxBar, double maxKgPerTick) {
        if (gameTick != this.tick) {
            this.tick = gameTick;
            this.acceptedThisTick = 0;
        }
        List<JetHit> out = new ArrayList<>();
        int seen = 0;
        for (JetHit hit : hits) {
            if (++seen > MAX_PER_PACKET || this.acceptedThisTick >= MAX_PER_TICK) {
                this.rejected++;
                continue;
            }
            if (!valid(hit, nozzle, maxBar, maxKgPerTick) || hit.waterKg() > this.budget) {
                this.rejected++;
                continue;
            }
            this.budget -= hit.waterKg();
            this.acceptedThisTick++;
            out.add(hit);
        }
        return out;
    }

    public static boolean valid(JetHit hit, Vec3 nozzle, double maxBar, double maxKgPerTick) {
        if (hit == null || hit.pos() == null || hit.face() == null || hit.point() == null || nozzle == null) {
            return false;
        }
        Vec3 point = hit.point();
        if (!finite(point.x) || !finite(point.y) || !finite(point.z) || !finite(hit.radius()) || !finite(hit.waterKg())
                || !finite(hit.impactBar()) || !finite(hit.angleCos()) || !finite(maxBar) || !finite(maxKgPerTick)) {
            return false;
        }
        Vec3 center = Vec3.atCenterOf(hit.pos());
        if (point.distanceTo(center) > MAX_OFFSET || center.distanceTo(nozzle) > MAX_RANGE) {
            return false;
        }
        if (hit.radius() < 0.0 || hit.radius() > MAX_RADIUS) {
            return false;
        }
        if (hit.impactBar() < 0.0 || hit.impactBar() > Math.max(MIN_BAR, maxBar * BAR_MARGIN)) {
            return false;
        }
        if (hit.waterKg() <= 0.0 || hit.waterKg() > maxKgPerTick) {
            return false;
        }
        return hit.angleCos() >= 0.0 && hit.angleCos() <= 1.0;
    }

    private static boolean finite(double value) {
        return Double.isFinite(value);
    }
}
