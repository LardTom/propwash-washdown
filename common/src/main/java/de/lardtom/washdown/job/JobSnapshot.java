package de.lardtom.washdown.job;

import de.lardtom.washdown.dirt.DirtFace;
import de.lardtom.washdown.dirt.DirtKind;
import de.lardtom.washdown.dirt.DirtMap;
import de.lardtom.washdown.dirt.DirtSurface;
import de.lardtom.washdown.dirt.FaceCells;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;

import java.util.ArrayList;
import java.util.List;

public record JobSnapshot(long[] data, int faces, int amount, double cellSeconds, boolean chemical) {
    public static final int MAX_FACES = 16384;
    public static final int LONGS_PER_FACE = 4;
    public static final double CELL_AREA = 1.0 / DirtFace.CELLS;
    private static final Direction[] DIRECTIONS = Direction.values();

    public boolean tooLarge() {
        return this.faces > MAX_FACES;
    }

    public static double secondsPerSquareMetre(DirtKind kind) {
        return switch (kind) {
            case DIRT -> 3.0;
            case SOOT -> 9.0;
            case MOSS -> 8.0;
            case ALGAE, LIME, RUST -> 5.0;
        };
    }

    public static boolean needsFoam(DirtKind kind) {
        return kind == DirtKind.ALGAE || kind == DirtKind.LIME || kind == DirtKind.RUST;
    }

    public static JobSnapshot capture(DirtMap map, JobArea area) {
        LongArrayList out = new LongArrayList();
        int[] faces = {0};
        int[] amount = {0};
        double[] seconds = {0.0};
        boolean[] chemical = {false};
        forEach(map, area, (pos, dir, face) -> {
            faces[0]++;
            if (faces[0] > MAX_FACES) {
                return;
            }
            out.add(pos.asLong());
            out.add(dir.ordinal());
            out.add(face.lo());
            out.add(face.hi());
            for (int i = 0; i < DirtFace.CELLS; i++) {
                int a = face.amount(i);
                if (a <= 0) {
                    continue;
                }
                DirtKind kind = face.kind(i);
                amount[0] += a;
                seconds[0] += secondsPerSquareMetre(kind) * CELL_AREA * (0.5 + 0.5 * a / (double) DirtFace.MAX_AMOUNT);
                chemical[0] |= needsFoam(kind);
            }
        });
        if (faces[0] > MAX_FACES) {
            return new JobSnapshot(new long[0], faces[0], 0, 0.0, false);
        }
        return new JobSnapshot(out.toLongArray(), faces[0], amount[0], seconds[0], chemical[0]);
    }

    public static int amount(DirtMap map, JobArea area) {
        int[] sum = {0};
        forEach(map, area, (pos, dir, face) -> sum[0] += face.total());
        return sum[0];
    }

    public static int restore(DirtMap map, DirtSurface surface, JobArea area, long[] data) {
        List<BlockPos> positions = new ArrayList<>();
        List<Direction> dirs = new ArrayList<>();
        forEachAny(map, area, (pos, dir, face) -> {
            positions.add(pos);
            dirs.add(dir);
        });
        for (int i = 0; i < positions.size(); i++) {
            map.remove(positions.get(i), dirs.get(i));
        }
        int restored = 0;
        for (int i = 0; i + LONGS_PER_FACE <= data.length; i += LONGS_PER_FACE) {
            BlockPos pos = BlockPos.of(data[i]);
            int ordinal = (int) data[i + 1];
            if (ordinal < 0 || ordinal >= DIRECTIONS.length || !area.contains(pos)) {
                continue;
            }
            Direction dir = DIRECTIONS[ordinal];
            FaceCells cells = surface.cells(pos, dir);
            if (!cells.any()) {
                continue;
            }
            DirtFace face = map.getOrCreate(pos, dir);
            face.copyFrom(new DirtFace(data[i + 2], data[i + 3], 0, 0L));
            for (int c = 0; c < DirtFace.CELLS; c++) {
                if (!cells.valid(c) && face.amount(c) > 0) {
                    face.set(c, face.kind(c), 0);
                }
            }
            if (face.empty()) {
                map.remove(pos, dir);
                continue;
            }
            map.changed(pos, dir);
            restored++;
        }
        return restored;
    }

    interface FaceVisitor {
        void visit(BlockPos pos, Direction dir, DirtFace face);
    }

    static void forEach(DirtMap map, JobArea area, FaceVisitor visitor) {
        forEachAny(map, area, (pos, dir, face) -> {
            if (face.dirty()) {
                visitor.visit(pos, dir, face);
            }
        });
    }

    static void forEachAny(DirtMap map, JobArea area, FaceVisitor visitor) {
        int minCx = area.min().getX() >> 4;
        int maxCx = area.max().getX() >> 4;
        int minCz = area.min().getZ() >> 4;
        int maxCz = area.max().getZ() >> 4;
        for (int cx = minCx; cx <= maxCx; cx++) {
            for (int cz = minCz; cz <= maxCz; cz++) {
                long chunk = ChunkPos.pack(cx, cz);
                if (!map.hasChunk(chunk)) {
                    continue;
                }
                map.forEachFace(chunk, (local, face) -> {
                    BlockPos pos = DirtMap.posOf(chunk, local);
                    if (area.contains(pos)) {
                        visitor.visit(pos, DirtMap.dirOf(local), face);
                    }
                });
            }
        }
    }
}
