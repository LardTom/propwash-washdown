package de.lardtom.washdown.water;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HitFilterTest {
    private static final Vec3 NOZZLE = new Vec3(0.5, 10.5, 3.5);
    private static final BlockPos WALL = new BlockPos(0, 10, 0);
    private static final double BAR = 120.0;
    private static final double KG_TICK = 21.0 / 60.0 * 0.05;

    private static JetHit good() {
        return new JetHit(WALL, Direction.SOUTH, new Vec3(0.5, 10.5, 1.0), 0.15, 0.002, 60.0, 0.95, false);
    }

    private static JetHit with(Vec3 point, BlockPos pos, double radius, double water, double bar, double cos) {
        return new JetHit(pos, Direction.SOUTH, point, radius, water, bar, cos, false);
    }

    @Test
    void acceptsAPlausibleHit() {
        assertTrue(HitFilter.valid(good(), NOZZLE, BAR, KG_TICK));
    }

    @Test
    void rejectsManipulatedValues() {
        JetHit g = good();
        List<JetHit> bad = List.of(
                with(new Vec3(Double.NaN, 10.5, 1.0), WALL, 0.15, 0.002, 60.0, 0.9),
                with(g.point(), WALL, Double.POSITIVE_INFINITY, 0.002, 60.0, 0.9),
                with(g.point(), WALL, 0.15, Double.NaN, 60.0, 0.9),
                with(g.point(), WALL, 0.15, 0.002, Double.NEGATIVE_INFINITY, 0.9),
                with(g.point(), WALL, 0.15, 0.002, 60.0, Double.NaN),
                with(new Vec3(0.5, 12.5, 1.0), WALL, 0.15, 0.002, 60.0, 0.9),
                with(new Vec3(0.5, 10.5, -12.5), new BlockPos(0, 10, -13), 0.15, 0.002, 60.0, 0.9),
                with(g.point(), WALL, 0.6, 0.002, 60.0, 0.9),
                with(g.point(), WALL, -0.1, 0.002, 60.0, 0.9),
                with(g.point(), WALL, 0.15, 0.002, BAR * 1.11, 0.9),
                with(g.point(), WALL, 0.15, 0.002, -1.0, 0.9),
                with(g.point(), WALL, 0.15, KG_TICK * 1.01, 60.0, 0.9),
                with(g.point(), WALL, 0.15, 0.0, 60.0, 0.9),
                with(g.point(), WALL, 0.15, 0.002, 60.0, 1.01),
                with(g.point(), WALL, 0.15, 0.002, 60.0, -0.01),
                new JetHit(WALL, null, g.point(), 0.15, 0.002, 60.0, 0.9, false));
        for (JetHit hit : bad) {
            assertFalse(HitFilter.valid(hit, NOZZLE, BAR, KG_TICK), "angenommen: " + hit);
        }
        assertTrue(HitFilter.valid(with(g.point(), WALL, 0.5, KG_TICK, BAR * 1.1, 1.0), NOZZLE, BAR, KG_TICK), "Grenzwerte zählen noch");
        assertFalse(HitFilter.valid(good(), NOZZLE, Double.NaN, KG_TICK));
    }

    @Test
    void limitsCountPerPacketTickAndWater() {
        HitFilter filter = new HitFilter();
        filter.refill(1000.0, 1000.0);
        List<JetHit> many = new ArrayList<>();
        for (int i = 0; i < 200; i++) {
            many.add(good());
        }
        assertEquals(HitFilter.MAX_PER_PACKET, filter.filter(1L, many, NOZZLE, BAR, KG_TICK).size());
        assertEquals(HitFilter.MAX_PER_TICK - HitFilter.MAX_PER_PACKET, filter.filter(1L, many, NOZZLE, BAR, KG_TICK).size());
        assertEquals(0, filter.filter(1L, many, NOZZLE, BAR, KG_TICK).size(), "mehr als erlaubt je Tick");
        assertEquals(HitFilter.MAX_PER_PACKET, filter.filter(2L, many, NOZZLE, BAR, KG_TICK).size(), "neuer Tick zählt neu");
        HitFilter dry = new HitFilter();
        dry.refill(0.005, 0.005);
        assertEquals(2, dry.filter(5L, List.of(good(), good(), good()), NOZZLE, BAR, KG_TICK).size(), "Wasserbudget nicht eingehalten");
        assertEquals(0, dry.filter(6L, List.of(good()), NOZZLE, BAR, KG_TICK).size());
        HitFilter fresh = new HitFilter();
        fresh.refill(Double.NaN, 10.0);
        fresh.refill(-5.0, 10.0);
        assertEquals(0.0, fresh.budget());
    }
}
