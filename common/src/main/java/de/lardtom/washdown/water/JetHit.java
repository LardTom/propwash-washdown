package de.lardtom.washdown.water;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

public record JetHit(BlockPos pos, Direction face, Vec3 point, double radius, double waterKg, double impactBar,
                     double angleCos, boolean foam) {
}
