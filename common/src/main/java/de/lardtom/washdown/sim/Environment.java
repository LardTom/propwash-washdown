package de.lardtom.washdown.sim;

public record Environment(double groundDistance, boolean onGround, boolean infiniteBattery, double skyView, double windX, double windZ,
                          double wallDistance, double wallX, double wallZ, Clearance clearance, double brakeDistance) {
    public static final double CLEAR = Double.POSITIVE_INFINITY;
    public static final double BRAKE_DEFAULT = 3.0;
    public static final Environment AIR = new Environment(1000.0, false, false, 1.0, 0.0, 0.0, CLEAR, 0.0, 0.0, Clearance.NONE, BRAKE_DEFAULT);

    public static Environment ground(double distance, boolean onGround) {
        return AIR.withGround(distance, onGround);
    }

    public Environment withGround(double distance, boolean grounded) {
        return new Environment(distance, grounded, this.infiniteBattery, this.skyView, this.windX, this.windZ, this.wallDistance, this.wallX,
                this.wallZ, this.clearance, this.brakeDistance);
    }

    public Environment withSky(double value) {
        return new Environment(this.groundDistance, this.onGround, this.infiniteBattery, value, this.windX, this.windZ, this.wallDistance,
                this.wallX, this.wallZ, this.clearance, this.brakeDistance);
    }

    public Environment withWind(double x, double z) {
        return new Environment(this.groundDistance, this.onGround, this.infiniteBattery, this.skyView, x, z, this.wallDistance, this.wallX,
                this.wallZ, this.clearance, this.brakeDistance);
    }

    public Environment withWall(double distance, double towardX, double towardZ) {
        double length = Math.hypot(towardX, towardZ);
        double nx = length > 1.0e-9 ? towardX / length : 0.0;
        double nz = length > 1.0e-9 ? towardZ / length : 0.0;
        return new Environment(this.groundDistance, this.onGround, this.infiniteBattery, this.skyView, this.windX, this.windZ, distance, nx, nz,
                this.clearance, this.brakeDistance);
    }

    public Environment withClearance(Clearance value) {
        return new Environment(this.groundDistance, this.onGround, this.infiniteBattery, this.skyView, this.windX, this.windZ, this.wallDistance,
                this.wallX, this.wallZ, value, this.brakeDistance);
    }

    public Environment withBrakeDistance(double meters) {
        return new Environment(this.groundDistance, this.onGround, this.infiniteBattery, this.skyView, this.windX, this.windZ, this.wallDistance,
                this.wallX, this.wallZ, this.clearance, meters);
    }

    public Environment withInfiniteBattery(boolean value) {
        return new Environment(this.groundDistance, this.onGround, value, this.skyView, this.windX, this.windZ, this.wallDistance, this.wallX,
                this.wallZ, this.clearance, this.brakeDistance);
    }

    public double windSpeed() {
        return Math.hypot(this.windX, this.windZ);
    }
}
