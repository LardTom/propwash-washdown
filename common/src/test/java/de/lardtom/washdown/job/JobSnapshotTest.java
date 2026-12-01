package de.lardtom.washdown.job;

import de.lardtom.washdown.dirt.DirtFace;
import de.lardtom.washdown.dirt.DirtKind;
import de.lardtom.washdown.dirt.DirtMap;
import de.lardtom.washdown.dirt.DirtSurface;
import de.lardtom.washdown.dirt.FaceCells;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JobSnapshotTest {
    private static final DirtSurface FULL = (pos, dir) -> FaceCells.full(0.0F);

    private static void paint(DirtMap map, BlockPos pos, Direction dir, DirtKind kind, int amount) {
        DirtFace face = map.getOrCreate(pos, dir);
        for (int i = 0; i < DirtFace.CELLS; i++) {
            face.set(i, kind, amount);
        }
        map.changed(pos, dir);
    }

    @Test
    void captureCountsOnlyTheAreaAndRestoreBringsItBack() {
        DirtMap map = new DirtMap();
        for (int x = 0; x < 4; x++) {
            for (int y = 64; y < 67; y++) {
                paint(map, new BlockPos(x, y, 20), Direction.NORTH, x % 2 == 0 ? DirtKind.DIRT : DirtKind.ALGAE, 12);
            }
        }
        paint(map, new BlockPos(30, 64, 20), Direction.NORTH, DirtKind.SOOT, 15);
        JobArea area = JobArea.of(new BlockPos(0, 64, 20), new BlockPos(3, 66, 20));
        JobSnapshot snapshot = JobSnapshot.capture(map, area);
        assertEquals(12, snapshot.faces());
        assertEquals(12 * 16 * 12, snapshot.amount());
        assertTrue(snapshot.chemical());
        assertTrue(snapshot.cellSeconds() > 0.0);
        assertFalse(snapshot.tooLarge());
        assertEquals(12 * JobSnapshot.LONGS_PER_FACE, snapshot.data().length);
        for (int x = 0; x < 4; x++) {
            map.remove(new BlockPos(x, 64, 20), Direction.NORTH);
        }
        DirtFace half = map.get(new BlockPos(0, 65, 20), Direction.NORTH);
        half.set(0, DirtKind.DIRT, 0);
        half.setFoam(DirtFace.MAX_FOAM, 99L);
        paint(map, new BlockPos(2, 66, 20), Direction.SOUTH, DirtKind.RUST, 5);
        assertEquals(12 * 16 * 12 - 4 * 16 * 12 - 12, JobSnapshot.amount(map, area) - 16 * 5);
        int restored = JobSnapshot.restore(map, FULL, area, snapshot.data());
        assertEquals(12, restored);
        assertEquals(snapshot.amount(), JobSnapshot.amount(map, area));
        assertNull(map.get(new BlockPos(2, 66, 20), Direction.SOUTH), "Schmutz, der nicht im Schnappschuss war, ist weg");
        assertEquals(0, map.get(new BlockPos(0, 65, 20), Direction.NORTH).foam(), "Schaum kommt nicht mit zurück");
        assertEquals(15 * 16, JobSnapshot.amount(map, JobArea.of(new BlockPos(30, 64, 20), new BlockPos(30, 64, 20))), "außerhalb unverändert");
    }

    @Test
    void restoreSkipsFacesWithoutABlock() {
        DirtMap map = new DirtMap();
        paint(map, new BlockPos(0, 64, 0), Direction.UP, DirtKind.MOSS, 9);
        paint(map, new BlockPos(1, 64, 0), Direction.UP, DirtKind.MOSS, 9);
        JobArea area = JobArea.of(new BlockPos(0, 64, 0), new BlockPos(1, 64, 0));
        JobSnapshot snapshot = JobSnapshot.capture(map, area);
        map.clear();
        BlockPos gone = new BlockPos(1, 64, 0);
        DirtSurface surface = (pos, dir) -> pos.equals(gone) ? FaceCells.NONE : FaceCells.full(0.0F);
        assertEquals(1, JobSnapshot.restore(map, surface, area, snapshot.data()));
        assertNull(map.get(gone, Direction.UP));
    }

    @Test
    void restoreIgnoresTamperedEntries() {
        DirtMap map = new DirtMap();
        JobArea area = JobArea.of(BlockPos.ZERO, new BlockPos(3, 3, 3));
        long[] data = {new BlockPos(100, 0, 0).asLong(), 0L, -1L, -1L, BlockPos.ZERO.asLong(), 99L, -1L, -1L, BlockPos.ZERO.asLong()};
        assertEquals(0, JobSnapshot.restore(map, FULL, area, data));
        assertTrue(map.isEmpty());
    }

    @Test
    void tooManyFacesIsRejected() {
        DirtMap map = new DirtMap();
        Set<Long> seen = new HashSet<>();
        int faces = 0;
        for (int x = 0; x < 64 && faces <= JobSnapshot.MAX_FACES; x++) {
            for (int y = 0; y < 64 && faces <= JobSnapshot.MAX_FACES; y++) {
                for (Direction dir : Direction.values()) {
                    BlockPos pos = new BlockPos(x, y, 0);
                    paint(map, pos, dir, DirtKind.DIRT, 1);
                    seen.add(pos.asLong() * 8 + dir.ordinal());
                    faces++;
                }
            }
        }
        JobSnapshot snapshot = JobSnapshot.capture(map, JobArea.of(BlockPos.ZERO, new BlockPos(63, 63, 0)));
        assertTrue(snapshot.tooLarge(), "Flächen " + snapshot.faces());
        assertEquals(0, snapshot.data().length);
        assertTrue(seen.size() > JobSnapshot.MAX_FACES);
    }
}
