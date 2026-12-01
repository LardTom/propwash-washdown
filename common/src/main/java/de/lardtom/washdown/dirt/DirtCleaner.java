package de.lardtom.washdown.dirt;

import de.lardtom.washdown.water.JetHit;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class DirtCleaner {
    public static final double MIN_SPOT = 0.08;
    public static final double DEPTH_TOLERANCE = 0.55;
    public static final double SAME_PLANE = 0.01;
    public static final double MAX_POINT_OFFSET = 1.5;
    public static final double MAX_SPOT = 0.5;
    public static final double REJECT_SPOT = 4.0;
    public static final double MAX_WATER_KG = 0.1;
    public static final double MAX_BAR = 200.0;

    private DirtCleaner() {
    }

    public record Result(int removed, int deposited, int foamChanges, int cells) {
        public static final Result NONE = new Result(0, 0, 0, 0);
    }

    private static final class Tally {
        int removed;
        int deposited;
        int foamChanges;
        int cells;

        Result result() {
            return new Result(this.removed, this.deposited, this.foamChanges, this.cells);
        }
    }

    private record Target(int index, double weight) {
    }

    private static final class FaceTargets {
        final BlockPos pos;
        final FaceCells cells;
        final List<Target> targets = new ArrayList<>();
        double weight;

        FaceTargets(BlockPos pos, FaceCells cells) {
            this.pos = pos;
            this.cells = cells;
        }
    }

    private record Flow(BlockPos pos, FaceCells cells, int index, DirtKind kind, int units) {
    }

    public static Result apply(DirtMap map, DirtSurface surface, List<JetHit> hits, long now, CleaningSpeed speed, boolean runoff) {
        Tally tally = new Tally();
        for (JetHit hit : hits) {
            applyHit(map, surface, hit, now, speed, runoff, tally);
        }
        return tally.result();
    }

    public static @Nullable JetHit sanitize(@Nullable JetHit hit) {
        if (hit == null || hit.pos() == null || hit.face() == null || hit.point() == null) {
            return null;
        }
        Vec3 point = hit.point();
        if (!Double.isFinite(point.x) || !Double.isFinite(point.y) || !Double.isFinite(point.z)) {
            return null;
        }
        BlockPos pos = hit.pos();
        double dx = point.x - (pos.getX() + 0.5);
        double dy = point.y - (pos.getY() + 0.5);
        double dz = point.z - (pos.getZ() + 0.5);
        if (dx * dx + dy * dy + dz * dz > MAX_POINT_OFFSET * MAX_POINT_OFFSET) {
            return null;
        }
        double radius = hit.radius();
        double kg = hit.waterKg();
        double bar = hit.impactBar();
        double cos = hit.angleCos();
        if (!Double.isFinite(radius) || radius > REJECT_SPOT || !Double.isFinite(kg) || !(kg > 0.0) || !Double.isFinite(bar)
                || !Double.isFinite(cos)) {
            return null;
        }
        return new JetHit(pos.immutable(), hit.face(), point, Math.clamp(radius, 0.0, MAX_SPOT), Math.min(kg, MAX_WATER_KG), Math.clamp(bar, 0.0, MAX_BAR),
                Math.min(1.0, Math.abs(cos)), hit.foam());
    }

    private static void applyHit(DirtMap map, DirtSurface surface, JetHit raw, long now, CleaningSpeed speed, boolean runoff, Tally tally) {
        JetHit hit = sanitize(raw);
        if (hit == null) {
            return;
        }
        double kg = hit.waterKg();
        Direction dir = hit.face();
        Map<BlockPos, FaceTargets> faces = targets(surface, hit);
        if (faces.isEmpty()) {
            return;
        }
        double total = 0.0;
        for (FaceTargets group : faces.values()) {
            total += group.weight;
        }
        if (!(total > 0.0)) {
            return;
        }
        List<Flow> flows = new ArrayList<>();
        for (FaceTargets group : faces.values()) {
            double faceKg = kg * group.weight / total;
            DirtFace face = map.get(group.pos, dir);
            boolean changed = false;
            if (hit.foam()) {
                if (face == null) {
                    face = map.getOrCreate(group.pos, dir);
                }
                if (addFoam(face, faceKg * speed.factor(), now)) {
                    changed = true;
                    tally.foamChanges++;
                }
            }
            if (face == null) {
                continue;
            }
            boolean activated = !hit.foam() && face.activated(now, speed.dwellTicks(), speed.looseTicks());
            for (Target target : group.targets) {
                int index = target.index();
                int amount = face.amount(index);
                if (amount == 0) {
                    continue;
                }
                DirtKind kind = face.kind(index);
                double cellKg = kg * target.weight() / total;
                double units = cellKg * Removal.unitsPerKg(kind, hit.impactBar(), hit.angleCos(), activated) * speed.factor();
                if (!(units > 0.0)) {
                    continue;
                }
                float[] carry = face.removeCarry();
                carry[index] += (float) units;
                int whole = (int) carry[index];
                if (whole <= 0) {
                    continue;
                }
                whole = Math.min(whole, amount);
                carry[index] -= whole;
                face.set(index, kind, amount - whole);
                changed = true;
                tally.removed += whole;
                tally.cells++;
                if (runoff && FaceAxes.vertical(dir)) {
                    flows.add(new Flow(group.pos, group.cells, index, kind, whole));
                }
            }
            if (!hit.foam() && face.foam() > 0 && rinseFoam(face, faceKg * speed.factor(), now, speed.dwellTicks())) {
                changed = true;
                tally.foamChanges++;
            }
            if (changed) {
                map.changed(group.pos, dir);
            }
        }
        for (Flow flow : flows) {
            tally.deposited += deposit(map, surface, flow.pos(), dir, flow.cells(), flow.index(), flow.kind(), flow.units());
        }
    }

    private static Map<BlockPos, FaceTargets> targets(DirtSurface surface, JetHit hit) {
        Direction dir = hit.face();
        Vec3 point = hit.point();
        double pu = FaceAxes.u(point, dir);
        double pv = FaceAxes.v(point, dir);
        double pa = FaceAxes.along(point, dir);
        double spot = Math.clamp(hit.radius(), MIN_SPOT, MAX_SPOT);
        double reach = spot * 2.0 + 0.2;
        int along = FaceAxes.blockAlong(hit.pos(), dir);
        int span = (int) Math.ceil(reach) + 2;
        long baseU = FaceAxes.blockU(hit.pos(), dir);
        long baseV = FaceAxes.blockV(hit.pos(), dir);
        int u0 = (int) Math.max(baseU - span, (long) Math.floor(pu - reach));
        int u1 = (int) Math.min(baseU + span, (long) Math.floor(pu + reach));
        int v0 = (int) Math.max(baseV - span, (long) Math.floor(pv - reach));
        int v1 = (int) Math.min(baseV + span, (long) Math.floor(pv + reach));
        Map<BlockPos, FaceTargets> faces = new LinkedHashMap<>();
        for (int bu = u0; bu <= u1; bu++) {
            for (int bv = v0; bv <= v1; bv++) {
                BlockPos pos = FaceAxes.at(dir, along, bu, bv);
                FaceCells cells = surface.cells(pos, dir);
                if (!cells.any()) {
                    continue;
                }
                FaceTargets group = null;
                for (int i = 0; i < DirtFace.CELLS; i++) {
                    if (!cells.valid(i) || Math.abs(along + cells.depth(i) - pa) > DEPTH_TOLERANCE) {
                        continue;
                    }
                    double du = bu + FaceAxes.cellCenter(DirtFace.col(i)) - pu;
                    double dv = bv + FaceAxes.cellCenter(DirtFace.row(i)) - pv;
                    double d2 = du * du + dv * dv;
                    if (d2 > reach * reach) {
                        continue;
                    }
                    double weight = Math.exp(-d2 / (spot * spot));
                    if (weight < 1.0e-4) {
                        continue;
                    }
                    if (group == null) {
                        group = faces.computeIfAbsent(pos, key -> new FaceTargets(key, cells));
                    }
                    group.targets.add(new Target(i, weight));
                    group.weight += weight;
                }
            }
        }
        if (faces.isEmpty()) {
            FaceCells cells = surface.cells(hit.pos(), dir);
            int index = FaceAxes.cellAt(point, hit.pos(), dir);
            if (cells.valid(index)) {
                FaceTargets group = new FaceTargets(hit.pos().immutable(), cells);
                group.targets.add(new Target(index, 1.0));
                group.weight = 1.0;
                faces.put(group.pos, group);
            }
        }
        return faces;
    }

    static boolean addFoam(DirtFace face, double kg, long now) {
        int before = face.foam();
        if (before >= DirtFace.MAX_FOAM) {
            return false;
        }
        if (before == 0 && face.loosened()) {
            face.clearLoosened();
        }
        float carry = face.foamCarry() + (float) (kg * Removal.FOAM_PER_KG);
        int whole = (int) carry;
        if (whole <= 0) {
            face.foamCarry(carry);
            return false;
        }
        int after = Math.min(DirtFace.MAX_FOAM, before + whole);
        face.setFoam(after, before == 0 ? now : face.foamTick());
        face.foamCarry(after >= DirtFace.MAX_FOAM ? 0.0F : carry - whole);
        return after != before;
    }

    static boolean rinseFoam(DirtFace face, double kg, long now, int dwellTicks) {
        int before = face.foam();
        float carry = face.foamCarry() + (float) (kg * Removal.RINSE_FOAM_PER_KG);
        int whole = (int) carry;
        if (whole <= 0) {
            face.foamCarry(carry);
            return false;
        }
        int after = Math.max(0, before - whole);
        if (after == 0 && face.dwellDone(now, dwellTicks)) {
            face.loosen(now);
            return true;
        }
        long tick = face.foamTick();
        face.setFoam(after, tick);
        if (after > 0) {
            face.foamCarry(carry - whole);
        }
        return after != before;
    }

    static int deposit(DirtMap map, DirtSurface surface, BlockPos pos, Direction dir, FaceCells cells, int index, DirtKind kind, int units) {
        int col = DirtFace.col(index);
        int row = DirtFace.row(index);
        BlockPos target = pos;
        FaceCells targetCells = cells;
        int targetIndex;
        if (row > 0) {
            targetIndex = DirtFace.index(col, row - 1);
        } else {
            target = pos.below();
            targetCells = surface.cells(target, dir);
            targetIndex = DirtFace.index(col, DirtFace.SIDE - 1);
        }
        if (!targetCells.valid(targetIndex)) {
            return 0;
        }
        double plane = FaceAxes.blockAlong(pos, dir) + cells.depth(index);
        double targetPlane = FaceAxes.blockAlong(target, dir) + targetCells.depth(targetIndex);
        if (Math.abs(plane - targetPlane) > SAME_PLANE) {
            return 0;
        }
        DirtFace face = map.getOrCreate(target, dir);
        int amount = face.amount(targetIndex);
        if (amount >= Removal.RUNOFF_CAP) {
            return 0;
        }
        float[] carry = face.depositCarry();
        carry[targetIndex] += (float) (units * Removal.RUNOFF_SHARE);
        int add = (int) carry[targetIndex];
        if (add <= 0) {
            return 0;
        }
        carry[targetIndex] -= add;
        add = Math.min(add, Removal.RUNOFF_CAP - amount);
        DirtKind newKind = amount == 0 ? kind.runoffKind() : face.kind(targetIndex);
        face.set(targetIndex, newKind, amount + add);
        map.changed(target, dir);
        return add;
    }
}
