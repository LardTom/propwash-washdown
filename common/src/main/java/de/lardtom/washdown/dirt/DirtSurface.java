package de.lardtom.washdown.dirt;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

@FunctionalInterface
public interface DirtSurface {
    FaceCells cells(BlockPos pos, Direction dir);
}
