package de.lardtom.washdown.client;

import de.lardtom.washdown.drone.WashDrone;
import de.lardtom.washdown.net.DroneStateS2C;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;

public final class DroneClientSync {
    private DroneClientSync() {
    }

    public static void onState(DroneStateS2C payload) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || !payload.state().finite()) {
            return;
        }
        Entity entity = minecraft.level.getEntity(payload.state().entityId());
        if (!(entity instanceof WashDrone drone)) {
            return;
        }
        if (payload.reset()) {
            if (drone.isLocalInstanceAuthoritative()) {
                drone.resetTo(payload.state());
            }
            return;
        }
        if (!drone.isLocalInstanceAuthoritative()) {
            drone.applyRemoteState(payload.state(), false);
        }
    }
}
