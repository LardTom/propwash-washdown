package de.lardtom.washdown.client;

import de.lardtom.washdown.drone.DroneType;
import de.lardtom.washdown.drone.WashDrone;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.joml.Quaternionf;

public final class DroneCamera {
    private DroneCamera() {
    }

    public static Fpv fpv(WashDrone drone, float partialTick) {
        Quaterniond body = drone.renderOrientationD(partialTick);
        DroneType.FpvMount mount = drone.droneType().fpv();
        Vec3 position = drone.renderBodyPoint(mount.x(), mount.y(), mount.z(), body, partialTick);
        Quaterniond look = new Quaterniond(body).rotateX(Math.toRadians(-mount.tilt()));
        return new Fpv(position, new Quaternionf((float) look.x, (float) look.y, (float) look.z, (float) look.w));
    }

    public record Fpv(Vec3 position, Quaternionf rotation) {
    }
}
