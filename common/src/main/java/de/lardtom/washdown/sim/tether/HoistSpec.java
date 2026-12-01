package de.lardtom.washdown.sim.tether;

public record HoistSpec(double minLength, double maxLength, double speed, double fineSpeed, double fineZone, double ratingKg,
                        double slipFactor, double hookMass, double friction) {
    public static HoistSpec winch() {
        return new HoistSpec(0.10, 30.0, 1.2, 0.3, 1.0, 100.0, 1.1, 2.0, 0.6);
    }

    public double slipTension(double gravity) {
        return this.ratingKg * this.slipFactor * gravity;
    }
}
