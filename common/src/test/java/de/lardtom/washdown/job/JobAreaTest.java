package de.lardtom.washdown.job;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JobAreaTest {
    @Test
    void cornersInAnyOrder() {
        JobArea area = JobArea.of(new BlockPos(10, 70, -5), new BlockPos(4, 64, 3));
        assertEquals(new BlockPos(4, 64, -5), area.min());
        assertEquals(new BlockPos(10, 70, 3), area.max());
        assertEquals("7 x 7 x 9", area.size());
        assertTrue(area.contains(new BlockPos(4, 64, -5)));
        assertTrue(area.contains(new BlockPos(10, 70, 3)));
        assertFalse(area.contains(new BlockPos(11, 70, 3)));
    }

    @Test
    void sixtyFourPerSideIsTheLimit() {
        assertTrue(JobArea.of(BlockPos.ZERO, new BlockPos(63, 63, 63)).withinLimit());
        assertFalse(JobArea.of(BlockPos.ZERO, new BlockPos(64, 0, 0)).withinLimit());
        assertFalse(JobArea.of(BlockPos.ZERO, new BlockPos(0, 64, 0)).withinLimit());
        assertFalse(JobArea.of(new BlockPos(0, 0, -30000000), new BlockPos(0, 0, 30000000)).withinLimit());
    }

    @Test
    void distanceToTheBox() {
        JobArea area = JobArea.of(BlockPos.ZERO, new BlockPos(9, 9, 9));
        assertEquals(0.0, area.distanceTo(new Vec3(5, 5, 5)), 1.0e-9);
        assertEquals(5.0, area.distanceTo(new Vec3(15, 5, 5)), 1.0e-9);
        assertEquals(5.0, area.distanceTo(new Vec3(-3, -4, 5)), 1.0e-9);
    }

    @Test
    void flatLayerOnlyForOneBlockHighAreasWiderThanOneBlock() {
        assertTrue(JobArea.flatLayer(10, 1, 9), "Boden-Form wie beim Owner");
        assertTrue(JobArea.flatLayer(16, 1, 1), "unterste Reihe einer Wand");
        assertTrue(JobArea.of(new BlockPos(0, 71, 0), new BlockPos(9, 71, 8)).flatLayer());
        assertFalse(JobArea.flatLayer(1, 1, 1), "ein Block");
        assertFalse(JobArea.flatLayer(16, 6, 1), "Wand");
        assertFalse(JobArea.flatLayer(5, 2, 5));
    }
}
