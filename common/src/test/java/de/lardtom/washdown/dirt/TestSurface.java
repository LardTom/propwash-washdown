package de.lardtom.washdown.dirt;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class TestSurface implements DirtSurface {
    static final List<AABB> CUBE = List.of(new AABB(0, 0, 0, 1, 1, 1));
    static final List<AABB> PANE_X = List.of(new AABB(0, 0, 7 / 16.0, 1, 1, 9 / 16.0));

    private final Map<BlockPos, List<AABB>> blocks = new HashMap<>();

    TestSurface cube(int x, int y, int z) {
        this.blocks.put(new BlockPos(x, y, z), CUBE);
        return this;
    }

    TestSurface shape(int x, int y, int z, List<AABB> boxes) {
        this.blocks.put(new BlockPos(x, y, z), boxes);
        return this;
    }

    TestSurface wall(int x0, int x1, int y0, int y1, int z) {
        for (int x = x0; x <= x1; x++) {
            for (int y = y0; y <= y1; y++) {
                this.cube(x, y, z);
            }
        }
        return this;
    }

    @Override
    public FaceCells cells(BlockPos pos, Direction dir) {
        List<AABB> boxes = this.blocks.get(pos);
        if (boxes == null) {
            return FaceCells.NONE;
        }
        FaceCells cells = FaceCells.of(boxes, dir);
        List<AABB> neighbor = this.blocks.get(pos.relative(dir));
        return neighbor == null ? cells : cells.coveredBy(FaceCells.of(neighbor, dir.getOpposite()), dir);
    }
}
