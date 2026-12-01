package de.lardtom.washdown.dirt;

import de.lardtom.washdown.water.JetHit;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HostileHitTest {
    private static final BlockPos POS = new BlockPos(2, 66, 0);
    private static final Vec3 GOOD = new Vec3(2.5, 66.5, 1.0);

    private static DirtMap dirtyWall() {
        DirtMap map = new DirtMap();
        for (int x = 0; x <= 4; x++) {
            for (int y = 64; y <= 68; y++) {
                BlockPos pos = new BlockPos(x, y, 0);
                DirtFace face = map.getOrCreate(pos, Direction.SOUTH);
                for (int i = 0; i < DirtFace.CELLS; i++) {
                    face.set(i, DirtKind.DIRT, 15);
                }
                map.changed(pos, Direction.SOUTH);
            }
        }
        map.drainChanges();
        return map;
    }

    private static JetHit hit(BlockPos pos, Vec3 point, double radius, double kg, double bar, double cos) {
        return new JetHit(pos, Direction.SOUTH, point, radius, kg, bar, cos, false);
    }

    @Test
    @Timeout(value = 5, unit = TimeUnit.SECONDS)
    void manipulatedHitsChangeNothing() {
        double inf = Double.POSITIVE_INFINITY;
        double nan = Double.NaN;
        List<JetHit> bad = new ArrayList<>();
        bad.add(hit(POS, new Vec3(nan, 66.5, 1.0), 0.2, 0.002, 120, 1));
        bad.add(hit(POS, new Vec3(2.5, inf, 1.0), 0.2, 0.002, 120, 1));
        bad.add(hit(POS, new Vec3(2.5, 66.5, -inf), 0.2, 0.002, 120, 1));
        bad.add(hit(POS, GOOD, nan, 0.002, 120, 1));
        bad.add(hit(POS, GOOD, inf, 0.002, 120, 1));
        bad.add(hit(POS, GOOD, 1.0e12, 0.002, 120, 1));
        bad.add(hit(POS, GOOD, Double.MAX_VALUE, 0.002, 120, 1));
        bad.add(hit(POS, GOOD, 0.2, nan, 120, 1));
        bad.add(hit(POS, GOOD, 0.2, inf, 120, 1));
        bad.add(hit(POS, GOOD, 0.2, -1.0, 120, 1));
        bad.add(hit(POS, GOOD, 0.2, 0.002, nan, 1));
        bad.add(hit(POS, GOOD, 0.2, 0.002, inf, 1));
        bad.add(hit(POS, GOOD, 0.2, 0.002, 120, nan));
        bad.add(hit(POS, new Vec3(2.5, 66.5, 60.0), 0.2, 0.002, 120, 1));
        bad.add(hit(POS, new Vec3(1.0e9, 66.5, 1.0), 0.2, 0.002, 120, 1));
        bad.add(hit(new BlockPos(30000000, 66, 0), new Vec3(-30000000, 66.5, 1.0), 0.2, 0.002, 120, 1));
        bad.add(new JetHit(null, Direction.SOUTH, GOOD, 0.2, 0.002, 120, 1, false));
        bad.add(new JetHit(POS, null, GOOD, 0.2, 0.002, 120, 1, false));
        bad.add(new JetHit(POS, Direction.SOUTH, null, 0.2, 0.002, 120, 1, false));
        TestSurface surface = new TestSurface().wall(0, 4, 64, 68, 0);
        for (JetHit h : bad) {
            assertNull(DirtCleaner.sanitize(h), "verworfen: " + h);
            DirtMap map = dirtyWall();
            long[] before = map.encodeAll();
            int version = map.version();
            DirtCleaner.Result result = DirtCleaner.apply(map, surface, List.of(h), 100L, CleaningSpeed.reference(), true);
            assertEquals(DirtCleaner.Result.NONE, result, "keine Wirkung: " + h);
            assertEquals(version, map.version(), "nichts geändert: " + h);
            assertArrayEquals(before, map.encodeAll());
            assertTrue(map.drainChanges().isEmpty());
        }
    }

    @Test
    void oversizedValuesAreClamped() {
        JetHit clamped = DirtCleaner.sanitize(hit(POS, GOOD, 3.0, 50.0, 5000.0, -7.0));
        assertNotNull(clamped);
        assertEquals(DirtCleaner.MAX_SPOT, clamped.radius());
        assertEquals(DirtCleaner.MAX_WATER_KG, clamped.waterKg());
        assertEquals(DirtCleaner.MAX_BAR, clamped.impactBar());
        assertEquals(1.0, clamped.angleCos());
        DirtMap map = dirtyWall();
        TestSurface surface = new TestSurface().wall(0, 4, 64, 68, 0);
        CleaningSpeed fastest = CleaningSpeed.of(CleaningSpeed.MAX);
        DirtCleaner.Result one = DirtCleaner.apply(map, surface, List.of(hit(POS, GOOD, 3.0, 50.0, 5000.0, 1.0)), 100L, fastest, false);
        int maxPerHit = (int) Math.ceil(DirtCleaner.MAX_WATER_KG * Removal.unitsPerKg(DirtKind.DIRT, DirtCleaner.MAX_BAR, 1.0, false) * fastest.factor())
                + DirtFace.CELLS;
        assertTrue(one.removed() > 0 && one.removed() <= maxPerHit, "begrenzte Wirkung: " + one.removed());
    }

    @Test
    @Timeout(value = 5, unit = TimeUnit.SECONDS)
    void splatRejectsBrokenImpacts() {
        TestSurface surface = new TestSurface().wall(-2, 2, 63, 67, 0);
        double[][] points = {{Double.NaN, 65, 1}, {0, Double.POSITIVE_INFINITY, 1}, {4.0e7, 65, 1}, {0, 2.0e6, 1}};
        for (double[] p : points) {
            DirtMap map = new DirtMap();
            assertEquals(0, Splat.apply(map, surface, new Vec3(p[0], p[1], p[2]), Direction.SOUTH, DirtKind.DIRT, 0.9, 12, 1L), Arrays.toString(p));
            assertTrue(map.isEmpty());
        }
        DirtMap map = new DirtMap();
        assertEquals(0, Splat.apply(map, surface, new Vec3(0.5, 65.5, 1.0), Direction.SOUTH, DirtKind.DIRT, Double.NaN, 12, 1L));
        assertEquals(0, Splat.apply(map, surface, new Vec3(0.5, 65.5, 1.0), Direction.SOUTH, DirtKind.DIRT, Double.POSITIVE_INFINITY, 12, 1L));
        int huge = Splat.apply(map, surface, new Vec3(0.5, 65.5, 1.0), Direction.SOUTH, DirtKind.DIRT, 1.0e9, 99, 1L);
        assertTrue(huge > 0 && huge <= 25 * DirtFace.CELLS, "auf 2 m gekappt: " + huge);
    }
}
