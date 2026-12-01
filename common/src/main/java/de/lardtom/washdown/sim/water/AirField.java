package de.lardtom.washdown.sim.water;

import org.joml.Vector3d;
import org.joml.Vector3dc;

@FunctionalInterface
public interface AirField {
    AirField STILL = (x, y, z, out) -> out.zero();

    void velocity(double x, double y, double z, Vector3d out);

    static AirField wind(Vector3dc wind) {
        Vector3d copy = new Vector3d(wind);
        return (x, y, z, out) -> out.set(copy);
    }
}
