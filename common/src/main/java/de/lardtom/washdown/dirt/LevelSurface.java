package de.lardtom.washdown.dirt;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

public final class LevelSurface implements DirtSurface {
    private static final Map<VoxelShape, FaceCells[]> SHAPES = Collections.synchronizedMap(new WeakHashMap<>());

    private final Level level;

    public LevelSurface(Level level) {
        this.level = level;
    }

    @Override
    public FaceCells cells(BlockPos pos, Direction dir) {
        if (!this.level.isLoaded(pos)) {
            return FaceCells.NONE;
        }
        BlockState state = this.level.getBlockState(pos);
        FaceCells cells = shapeCells(this.level, pos, state, dir);
        if (!cells.any()) {
            return cells;
        }
        BlockPos next = pos.relative(dir);
        if (!this.level.isLoaded(next)) {
            return cells;
        }
        BlockState neighbor = this.level.getBlockState(next);
        if (neighbor.isAir()) {
            return cells;
        }
        return cells.coveredBy(shapeCells(this.level, next, neighbor, dir.getOpposite()), dir);
    }

    public static FaceCells shapeCells(Level level, BlockPos pos, BlockState state, Direction dir) {
        if (state.isAir() || state.getCollisionShape(level, pos).isEmpty()) {
            return FaceCells.NONE;
        }
        VoxelShape shape = state.getShape(level, pos);
        if (shape.isEmpty()) {
            return FaceCells.NONE;
        }
        if (shape == Shapes.block()) {
            return FaceCells.FULL[dir.ordinal()];
        }
        return cached(shape, dir);
    }

    private static FaceCells cached(VoxelShape shape, Direction dir) {
        FaceCells[] all = SHAPES.get(shape);
        if (all == null) {
            all = new FaceCells[6];
            for (Direction d : Direction.values()) {
                all[d.ordinal()] = FaceCells.of(shape.toAabbs(), d);
            }
            SHAPES.put(shape, all);
        }
        return all[dir.ordinal()];
    }
}
