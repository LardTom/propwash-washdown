package de.lardtom.washdown.dirt;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;

import java.util.ArrayList;
import java.util.List;

public final class DirtOps {
    private static final Direction[] DIRECTIONS = Direction.values();

    private DirtOps() {
    }

    public static int fill(DirtMap map, DirtSurface surface, BlockPos from, BlockPos to, DirtKind kind, int amount) {
        int minX = Math.min(from.getX(), to.getX());
        int minY = Math.min(from.getY(), to.getY());
        int minZ = Math.min(from.getZ(), to.getZ());
        int maxX = Math.max(from.getX(), to.getX());
        int maxY = Math.max(from.getY(), to.getY());
        int maxZ = Math.max(from.getZ(), to.getZ());
        int a = Math.clamp(amount, 0, DirtFace.MAX_AMOUNT);
        int faces = 0;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    cursor.set(x, y, z);
                    for (Direction dir : DIRECTIONS) {
                        FaceCells cells = surface.cells(cursor, dir);
                        if (!cells.any()) {
                            if (map.get(cursor, dir) != null && map.remove(cursor.immutable(), dir)) {
                                faces++;
                            }
                            continue;
                        }
                        BlockPos pos = cursor.immutable();
                        if (a == 0) {
                            if (map.remove(pos, dir)) {
                                faces++;
                            }
                            continue;
                        }
                        DirtFace face = map.getOrCreate(pos, dir);
                        face.clearCells();
                        face.setFoam(0, 0L);
                        for (int i = 0; i < DirtFace.CELLS; i++) {
                            if (cells.valid(i)) {
                                face.set(i, kind, a);
                            }
                        }
                        map.changed(pos, dir);
                        faces++;
                    }
                }
            }
        }
        return faces;
    }

    public static int clear(DirtMap map, BlockPos center, int radius) {
        int minCx = center.getX() - radius >> 4;
        int maxCx = center.getX() + radius >> 4;
        int minCz = center.getZ() - radius >> 4;
        int maxCz = center.getZ() + radius >> 4;
        double r2 = (radius + 0.5) * (radius + 0.5);
        int removed = 0;
        for (int cx = minCx; cx <= maxCx; cx++) {
            for (int cz = minCz; cz <= maxCz; cz++) {
                long chunk = ChunkPos.pack(cx, cz);
                if (!map.hasChunk(chunk)) {
                    continue;
                }
                List<BlockPos> positions = new ArrayList<>();
                List<Direction> dirs = new ArrayList<>();
                map.forEachFace(chunk, (local, face) -> {
                    BlockPos pos = DirtMap.posOf(chunk, local);
                    if (pos.distSqr(center) <= r2) {
                        positions.add(pos);
                        dirs.add(DirtMap.dirOf(local));
                    }
                });
                for (int i = 0; i < positions.size(); i++) {
                    if (map.remove(positions.get(i), dirs.get(i))) {
                        removed++;
                    }
                }
            }
        }
        return removed;
    }

    public static int revalidate(DirtMap map, DirtSurface surface, BlockPos pos, Direction dir) {
        DirtFace face = map.get(pos, dir);
        if (face == null) {
            return 0;
        }
        FaceCells cells = surface.cells(pos, dir);
        if (!cells.any()) {
            return map.remove(pos, dir) ? 1 : 0;
        }
        int cleared = 0;
        for (int i = 0; i < DirtFace.CELLS; i++) {
            if (!cells.valid(i) && face.amount(i) > 0) {
                face.set(i, face.kind(i), 0);
                cleared++;
            }
        }
        if (cleared > 0) {
            if (face.empty()) {
                map.remove(pos, dir);
            } else {
                map.changed(pos, dir);
            }
        }
        return cleared;
    }
}
