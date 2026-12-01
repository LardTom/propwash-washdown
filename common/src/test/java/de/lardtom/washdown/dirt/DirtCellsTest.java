package de.lardtom.washdown.dirt;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DirtCellsTest {
    @Test
    void everyCellKeepsKindAndAmount() {
        DirtFace face = new DirtFace();
        DirtKind[] kinds = DirtKind.values();
        for (int i = 0; i < DirtFace.CELLS; i++) {
            face.set(i, kinds[i % kinds.length], i % 16);
        }
        for (int i = 0; i < DirtFace.CELLS; i++) {
            assertEquals(i % 16, face.amount(i), "Menge Zelle " + i);
            if (i % 16 > 0) {
                assertEquals(kinds[i % kinds.length], face.kind(i), "Art Zelle " + i);
            } else {
                assertEquals(0, face.cell(i), "leere Zelle ist 0");
            }
        }
        face.set(3, DirtKind.RUST, 15);
        face.set(12, DirtKind.LIME, 9);
        assertEquals(0xFF & (DirtKind.RUST.code() << 4 | 15), face.cell(3));
        assertEquals(DirtKind.LIME, face.kind(12));
        assertEquals(9, face.amount(12));
        assertEquals(15, face.amount(3));
        face.set(12, DirtKind.LIME, 0);
        assertEquals(0, face.cell(12));
    }

    @Test
    void lowAndHighWordsAreSeparate() {
        DirtFace face = new DirtFace();
        face.set(7, DirtKind.SOOT, 15);
        assertEquals(0L, face.hi());
        face.set(8, DirtKind.MOSS, 1);
        assertTrue(face.hi() != 0L);
        assertEquals(15, face.amount(7));
        assertEquals(DirtKind.SOOT, face.kind(7));
        assertEquals(DirtKind.MOSS, face.kind(8));
        assertEquals(16, face.total());
        assertEquals(2, face.dirtyCells());
        assertEquals(DirtKind.SOOT, face.dominant());
        face.clearCells();
        assertFalse(face.dirty());
        assertTrue(face.empty());
        assertNull(face.dominant());
    }

    @Test
    void stagesFollowAmount() {
        assertEquals(0, DirtKind.stage(1));
        assertEquals(0, DirtKind.stage(3));
        assertEquals(1, DirtKind.stage(4));
        assertEquals(2, DirtKind.stage(11));
        assertEquals(3, DirtKind.stage(12));
        assertEquals(3, DirtKind.stage(15));
        for (DirtKind kind : DirtKind.values()) {
            assertEquals(kind, DirtKind.byId(kind.id()));
            assertEquals(kind, DirtKind.byCode(kind.code()));
        }
        assertNull(DirtKind.byId("glitter"));
    }

    @Test
    void keysRoundTripForNegativeAndHighPositions() {
        BlockPos[] positions = {new BlockPos(0, 0, 0), new BlockPos(-1, -64, -1), new BlockPos(-30000, 319, 29999), new BlockPos(17, -2000, -33),
                new BlockPos(5, 2000, 5)};
        for (BlockPos pos : positions) {
            for (Direction dir : Direction.values()) {
                long chunk = DirtMap.chunkKey(pos);
                int local = DirtMap.localKey(pos, dir);
                assertEquals(pos, DirtMap.posOf(chunk, local), "Position " + pos);
                assertEquals(dir, DirtMap.dirOf(local));
            }
        }
    }

    @Test
    void mapEncodesAndDecodesFacesWithFoam() {
        DirtMap map = new DirtMap();
        DirtFace a = map.getOrCreate(new BlockPos(3, 70, -9), Direction.SOUTH);
        a.set(0, DirtKind.ALGAE, 12);
        a.set(15, DirtKind.LIME, 3);
        a.setFoam(9, 123456789L);
        map.changed(new BlockPos(3, 70, -9), Direction.SOUTH);
        DirtFace b = map.getOrCreate(new BlockPos(-40, -10, 100), Direction.UP);
        b.set(5, DirtKind.RUST, 15);
        map.changed(new BlockPos(-40, -10, 100), Direction.UP);
        map.getOrCreate(new BlockPos(1, 1, 1), Direction.DOWN);
        long[] data = map.encodeAll();
        assertEquals(2 * DirtMap.LONGS_PER_FACE, data.length, "leere Flächen werden nicht gespeichert");
        DirtMap copy = new DirtMap();
        assertEquals(2, copy.decode(data, false));
        DirtFace ca = copy.get(new BlockPos(3, 70, -9), Direction.SOUTH);
        assertNotNull(ca);
        assertEquals(12, ca.amount(0));
        assertEquals(DirtKind.ALGAE, ca.kind(0));
        assertEquals(DirtKind.LIME, ca.kind(15));
        assertEquals(9, ca.foam());
        assertEquals(123456789L, ca.foamTick());
        DirtFace cb = copy.get(new BlockPos(-40, -10, 100), Direction.UP);
        assertNotNull(cb);
        assertEquals(DirtKind.RUST, cb.kind(5));
        assertEquals(2, copy.faceCount());
        long[] removal = new long[]{new BlockPos(3, 70, -9).asLong(), Direction.SOUTH.ordinal(), 0L, 0L};
        copy.decode(removal, false);
        assertNull(copy.get(new BlockPos(3, 70, -9), Direction.SOUTH));
    }

    @Test
    void cellsLieOnTheOuterShapeFace() {
        FaceCells slabTop = FaceCells.of(List.of(new AABB(0, 0, 0, 1, 0.5, 1)), Direction.UP);
        assertEquals(16, slabTop.validCount());
        assertEquals(0.5F, slabTop.depth(0), 1.0e-6);
        FaceCells slabSide = FaceCells.of(List.of(new AABB(0, 0, 0, 1, 0.5, 1)), Direction.SOUTH);
        assertEquals(8, slabSide.validCount(), "nur die unteren zwei Reihen");
        assertTrue(slabSide.valid(DirtFace.index(0, 0)));
        assertFalse(slabSide.valid(DirtFace.index(0, 3)));
        List<AABB> stairs = List.of(new AABB(0, 0, 0, 1, 0.5, 1), new AABB(0, 0.5, 0.5, 1, 1, 1));
        FaceCells stairFront = FaceCells.of(stairs, Direction.NORTH);
        assertEquals(16, stairFront.validCount());
        assertEquals(0.0F, stairFront.depth(DirtFace.index(1, 0)), 1.0e-6);
        assertEquals(0.5F, stairFront.depth(DirtFace.index(1, 3)), 1.0e-6);
        FaceCells stairTop = FaceCells.of(stairs, Direction.UP);
        assertEquals(0.5F, stairTop.depth(DirtFace.index(0, 0)), 1.0e-6);
        assertEquals(1.0F, stairTop.depth(DirtFace.index(0, 3)), 1.0e-6);
        FaceCells pane = FaceCells.of(TestSurface.PANE_X, Direction.SOUTH);
        assertEquals(16, pane.validCount());
        assertEquals(9 / 16.0F, pane.depth(5), 1.0e-6);
        assertFalse(pane.flatAndFull() && pane.atBoundary(0, Direction.SOUTH));
        FaceCells post = FaceCells.of(List.of(new AABB(6 / 16.0, 0, 6 / 16.0, 10 / 16.0, 1, 10 / 16.0)), Direction.SOUTH);
        assertEquals(8, post.validCount());
        assertEquals(6 / 16.0F, post.u0(DirtFace.index(1, 0)), 1.0e-6);
        assertEquals(0.5F, post.u1(DirtFace.index(1, 0)), 1.0e-6);
    }

    @Test
    void neighbourBlocksCoverTouchingCells() {
        TestSurface surface = new TestSurface().cube(0, 0, 0).cube(0, 0, 1).shape(1, 0, 0, List.of(new AABB(0, 0, 0, 1, 0.5, 1)));
        assertFalse(surface.cells(new BlockPos(0, 0, 0), Direction.SOUTH).any(), "zwischen zwei Blöcken");
        FaceCells east = surface.cells(new BlockPos(0, 0, 0), Direction.EAST);
        assertEquals(8, east.validCount(), "Platte deckt die untere Hälfte");
        assertTrue(east.valid(DirtFace.index(0, 3)));
        assertFalse(east.valid(DirtFace.index(0, 0)));
        assertEquals(16, surface.cells(new BlockPos(0, 0, 0), Direction.NORTH).validCount());
    }
}
