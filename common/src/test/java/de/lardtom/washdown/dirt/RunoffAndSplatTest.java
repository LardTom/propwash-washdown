package de.lardtom.washdown.dirt;

import de.lardtom.washdown.water.JetHit;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RunoffAndSplatTest {
    private static final int TPS = 20;

    private static int total(DirtMap map, BlockPos pos, Direction dir) {
        DirtFace face = map.get(pos, dir);
        return face == null ? 0 : face.total();
    }

    private static DirtMap runoffWall(TestSurface surface, boolean runoff, BlockPos top) {
        DirtMap map = new DirtMap();
        DirtFace face = map.getOrCreate(top, Direction.SOUTH);
        for (int i = 0; i < DirtFace.CELLS; i++) {
            face.set(i, DirtKind.SOOT, 15);
        }
        map.changed(top, Direction.SOUTH);
        double perHit = 21.0 / 60.0 / TPS / 4;
        long now = 0;
        for (int t = 0; t < 30 * TPS && total(map, top, Direction.SOUTH) > 0; t++) {
            List<JetHit> hits = List.of(
                    new JetHit(top, Direction.SOUTH, new Vec3(top.getX() + 0.3, top.getY() + 0.3, 1.0), 0.2, perHit, 120.0, 1.0, false),
                    new JetHit(top, Direction.SOUTH, new Vec3(top.getX() + 0.7, top.getY() + 0.3, 1.0), 0.2, perHit, 120.0, 1.0, false),
                    new JetHit(top, Direction.SOUTH, new Vec3(top.getX() + 0.3, top.getY() + 0.7, 1.0), 0.2, perHit, 120.0, 1.0, false),
                    new JetHit(top, Direction.SOUTH, new Vec3(top.getX() + 0.7, top.getY() + 0.7, 1.0), 0.2, perHit, 120.0, 1.0, false));
            DirtCleaner.apply(map, surface, hits, now++, CleaningSpeed.reference(), runoff);
        }
        return map;
    }

    @Test
    void runoffDirtiesCellsBelowOnTheSamePlane() {
        TestSurface surface = new TestSurface().wall(0, 0, 64, 68, 0);
        BlockPos top = new BlockPos(0, 68, 0);
        BlockPos below = top.below();
        DirtMap map = runoffWall(surface, true, top);
        assertEquals(0, total(map, top, Direction.SOUTH), "oben sauber");
        DirtFace face = map.get(below, Direction.SOUTH);
        int topRow = 0;
        int max = 0;
        if (face != null) {
            for (int col = 0; col < DirtFace.SIDE; col++) {
                int amount = face.amount(DirtFace.index(col, DirtFace.SIDE - 1));
                topRow += amount;
                max = Math.max(max, amount);
                if (amount > 0) {
                    assertEquals(DirtKind.SOOT, face.kind(DirtFace.index(col, DirtFace.SIDE - 1)));
                }
            }
        }
        System.out.println("[Abrinnen] obere Reihe der Fläche darunter: Summe " + topRow + ", höchstens " + max);
        assertTrue(topRow > 0, "Schmutzwasser läuft auf die Fläche darunter");
        assertTrue(max <= Removal.RUNOFF_CAP, "nur leicht schmutzig");
        assertEquals(0, total(map, new BlockPos(0, 69, 0), Direction.SOUTH));
        DirtMap off = runoffWall(surface, false, top);
        assertEquals(0, total(off, below, Direction.SOUTH), "Regel runoff aus");
    }

    @Test
    void runoffStopsAtADifferentPlane() {
        TestSurface surface = new TestSurface().cube(0, 68, 0).cube(0, 67, -1);
        BlockPos top = new BlockPos(0, 68, 0);
        DirtMap map = runoffWall(surface, true, top);
        assertEquals(0, total(map, new BlockPos(0, 67, -1), Direction.SOUTH), "zurückgesetzte Wand bekommt nichts");
    }

    @Test
    void floorsDoNotRunOff() {
        TestSurface surface = new TestSurface().wall(0, 2, 64, 64, 0).wall(0, 2, 64, 64, 1);
        DirtMap map = new DirtMap();
        BlockPos pos = new BlockPos(1, 64, 0);
        DirtFace face = map.getOrCreate(pos, Direction.UP);
        for (int i = 0; i < DirtFace.CELLS; i++) {
            face.set(i, DirtKind.DIRT, 15);
        }
        map.changed(pos, Direction.UP);
        for (int t = 0; t < 10 * TPS; t++) {
            DirtCleaner.apply(map, surface, List.of(new JetHit(pos, Direction.UP, new Vec3(1.5, 65.0, 0.5), 0.3, 0.0175, 120.0, 1.0, false)), t, CleaningSpeed.reference(), true);
        }
        assertEquals(0, total(map, pos, Direction.UP));
        assertEquals(0, total(map, pos.south(), Direction.UP), "kein Abrinnen auf dem Boden");
    }

    private static int splatCells(double radius, long seed) {
        TestSurface surface = new TestSurface().wall(-4, 4, 60, 70, 0);
        DirtMap map = new DirtMap();
        return Splat.apply(map, surface, new Vec3(0.5, 65.5, 1.0), Direction.SOUTH, DirtKind.MOSS, radius, 12, seed);
    }

    private static DirtMap splatMap(double radius, long seed) {
        TestSurface surface = new TestSurface().wall(-4, 4, 60, 70, 0);
        DirtMap map = new DirtMap();
        Splat.apply(map, surface, new Vec3(0.5, 65.5, 1.0), Direction.SOUTH, DirtKind.MOSS, radius, 12, seed);
        return map;
    }

    @Test
    void splatHasNoisyFallingEdge() {
        TestSurface surface = new TestSurface().wall(-4, 4, 60, 70, 0);
        DirtMap map = new DirtMap();
        Vec3 point = new Vec3(0.5, 65.5, 1.0);
        double radius = 0.9;
        int cells = Splat.apply(map, surface, point, Direction.SOUTH, DirtKind.MOSS, radius, 12, 42L);
        Set<Integer> amounts = new HashSet<>();
        int far = 0;
        int centre = 0;
        for (int x = -4; x <= 4; x++) {
            for (int y = 60; y <= 70; y++) {
                BlockPos pos = new BlockPos(x, y, 0);
                DirtFace face = map.get(pos, Direction.SOUTH);
                if (face == null) {
                    continue;
                }
                for (int i = 0; i < DirtFace.CELLS; i++) {
                    int amount = face.amount(i);
                    if (amount == 0) {
                        continue;
                    }
                    assertEquals(DirtKind.MOSS, face.kind(i));
                    amounts.add(amount);
                    Vec3 c = FaceAxes.cellPoint(pos, Direction.SOUTH, i, 1.0F);
                    if (c.distanceTo(point) >= radius) {
                        far++;
                    }
                    if (c.distanceTo(point) < 0.2) {
                        centre = Math.max(centre, amount);
                    }
                }
            }
        }
        System.out.println("[Fleck] mittel: " + cells + " Zellen, " + amounts.size() + " verschiedene Mengen, Mitte " + centre);
        assertTrue(cells >= 20, "mittlerer Fleck bedeckt mehrere Flächen");
        assertEquals(0, far, "nichts außerhalb des Radius");
        assertTrue(amounts.size() >= 4, "Rauschen ergibt verschiedene Mengen");
        assertTrue(centre >= 5, "Mitte deutlich schmutzig");
        int small = splatCells(0.45, 7L);
        int medium = splatCells(0.9, 7L);
        int large = splatCells(1.6, 7L);
        System.out.println("[Fleck] klein " + small + ", mittel " + medium + ", groß " + large + " Zellen");
        assertTrue(small < medium && medium < large, "Größe wirkt");
        assertTrue(!java.util.Arrays.equals(splatMap(0.9, 1L).encodeAll(), splatMap(0.9, 99L).encodeAll()), "Rauschen hängt vom Schuss ab");
    }

    @Test
    void splatWrapsAroundCornersButNotThroughPanes() {
        TestSurface corner = new TestSurface().wall(-3, 0, 60, 70, 0);
        DirtMap map = new DirtMap();
        Splat.apply(map, corner, new Vec3(0.85, 65.5, 1.0), Direction.SOUTH, DirtKind.DIRT, 0.9, 12, 5L);
        int side = 0;
        for (int y = 63; y <= 68; y++) {
            side += total(map, new BlockPos(0, y, 0), Direction.EAST);
        }
        assertTrue(side > 0, "Fleck läuft um die Ecke");
        assertEquals(0, total(map, new BlockPos(0, 65, 0), Direction.NORTH), "Rückseite der Wand bleibt sauber");

        TestSurface panes = new TestSurface();
        for (int x = -2; x <= 2; x++) {
            for (int y = 63; y <= 67; y++) {
                panes.shape(x, y, 0, TestSurface.PANE_X);
            }
        }
        DirtMap paneMap = new DirtMap();
        int cells = Splat.apply(paneMap, panes, new Vec3(0.5, 65.5, 9 / 16.0), Direction.SOUTH, DirtKind.LIME, 0.9, 12, 5L);
        int back = 0;
        for (int x = -2; x <= 2; x++) {
            for (int y = 63; y <= 67; y++) {
                back += total(paneMap, new BlockPos(x, y, 0), Direction.NORTH);
            }
        }
        assertTrue(cells > 0, "Glasscheibe bekommt Kalk");
        assertEquals(0, back, "nicht durch die Scheibe");
        DirtFace front = paneMap.get(new BlockPos(0, 65, 0), Direction.SOUTH);
        assertTrue(front != null && front.total() > 0);
    }

    @Test
    void hiddenFacesNeverGetDirt() {
        TestSurface surface = new TestSurface().wall(-2, 2, 63, 67, 0).wall(-2, 2, 63, 67, -1);
        DirtMap map = new DirtMap();
        Splat.apply(map, surface, new Vec3(0.5, 65.5, 1.0), Direction.SOUTH, DirtKind.RUST, 1.6, 15, 3L);
        DirtOps.fill(map, surface, new BlockPos(-2, 63, -1), new BlockPos(2, 67, 0), DirtKind.SOOT, 8);
        for (int x = -2; x <= 2; x++) {
            for (int y = 63; y <= 67; y++) {
                assertEquals(0, total(map, new BlockPos(x, y, 0), Direction.NORTH));
                assertEquals(0, total(map, new BlockPos(x, y, -1), Direction.SOUTH));
            }
        }
        assertTrue(total(map, new BlockPos(0, 65, 0), Direction.SOUTH) > 0);
        assertTrue(DirtOps.clear(map, new BlockPos(0, 65, 0), 4) > 0);
        assertEquals(0, map.faceCount());
    }
}
