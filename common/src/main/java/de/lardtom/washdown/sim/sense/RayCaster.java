package de.lardtom.washdown.sim.sense;

import org.joml.Vector3dc;

@FunctionalInterface
public interface RayCaster {
    double cast(Vector3dc from, Vector3dc direction, double maxDistance);
}
