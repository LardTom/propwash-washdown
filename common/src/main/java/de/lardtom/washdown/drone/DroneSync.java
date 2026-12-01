package de.lardtom.washdown.drone;

import de.lardtom.washdown.net.DroneCommandC2S;
import de.lardtom.washdown.net.DroneImpactC2S;
import de.lardtom.washdown.net.DroneStateC2S;
import de.lardtom.washdown.remote.RemoteServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.jspecify.annotations.Nullable;

public final class DroneSync {
    private DroneSync() {
    }

    private static @Nullable WashDrone piloted(ServerPlayer player, int entityId) {
        Entity entity = player.level().getEntity(entityId);
        return entity instanceof WashDrone drone && !drone.isRemoved() && drone.pilotId() == player.getId() ? drone : null;
    }

    public static void onPilotState(ServerPlayer player, DroneStateC2S payload) {
        WashDrone drone = piloted(player, payload.state().entityId());
        if (drone != null) {
            drone.server().acceptPilotState(player, payload.state());
        }
    }

    public static void onImpact(ServerPlayer player, DroneImpactC2S payload) {
        WashDrone drone = piloted(player, payload.entityId());
        if (drone != null && player.level() instanceof ServerLevel level && Float.isFinite(payload.deltaV())) {
            drone.server().acceptReportedImpact(level, Math.min(60.0F, Math.max(0.0F, payload.deltaV())));
        }
    }

    public static void onCommand(ServerPlayer player, DroneCommandC2S payload) {
        WashDrone drone = piloted(player, payload.entityId());
        if (drone != null && payload.command() == DroneCommandC2S.UNLINK) {
            RemoteServer.touch(player);
            drone.server().unlink(player, "washdown.status.unlinked");
        }
    }
}
