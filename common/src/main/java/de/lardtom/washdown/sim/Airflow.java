package de.lardtom.washdown.sim;

import org.joml.Vector3d;

import java.util.Random;

final class Airflow {
    static final double GUST_SECONDS = 2.5;
    static final double GUST_SHARE = 0.3;
    static final double GUST_VERTICAL = 0.1;
    static final double TURBULENCE_SECONDS = 0.25;

    private final double[] gust = new double[3];
    private final double[] torque = new double[3];
    private final double[] push = new double[3];
    private final Vector3d wind = new Vector3d();

    void update(Environment env, double dt, Random random) {
        step(this.gust, dt, GUST_SECONDS, random);
        step(this.torque, dt, TURBULENCE_SECONDS, random);
        step(this.push, dt, TURBULENCE_SECONDS, random);
        double mean = env.windSpeed();
        double sigma = GUST_SHARE * mean;
        this.wind.set(env.windX() + sigma * this.gust[0], GUST_VERTICAL * mean * this.gust[1], env.windZ() + sigma * this.gust[2]);
    }

    Vector3d wind() {
        return this.wind;
    }

    double torque(int axis) {
        return this.torque[axis];
    }

    double push(int axis) {
        return this.push[axis];
    }

    private static void step(double[] state, double dt, double tau, Random random) {
        double a = Math.exp(-dt / tau);
        double b = Math.sqrt(1.0 - a * a);
        for (int i = 0; i < state.length; i++) {
            state[i] = state[i] * a + b * random.nextGaussian();
        }
    }
}
