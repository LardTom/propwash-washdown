package de.lardtom.washdown.water;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;

public interface CleaningSink {
    void apply(ServerLevel level, ServerPlayer pilot, List<JetHit> hits);
}
