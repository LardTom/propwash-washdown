package de.lardtom.washdown.water;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;

public final class Cleaning {
    public static final int DEFAULT_DRIP_COLOR = 0x8C9096;
    public static volatile CleaningSink sink = (level, pilot, hits) -> {
    };
    public static volatile DripColor drip = (level, pos, face) -> DEFAULT_DRIP_COLOR;

    private Cleaning() {
    }

    public static int dripColor(Level level, BlockPos pos, Direction face) {
        return drip.color(level, pos, face);
    }

    @FunctionalInterface
    public interface DripColor {
        int color(Level level, BlockPos pos, Direction face);
    }
}
