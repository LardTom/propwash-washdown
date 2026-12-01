package de.lardtom.washdown.sim;

public record RateProfile(double centerDegPerSecond, double maxDegPerSecond, double expo) {
    public double radiansPerSecond(double stick) {
        double x = Math.max(-1.0, Math.min(1.0, stick));
        double a = Math.abs(x);
        double curve = this.expo * a * a * a + (1.0 - this.expo) * a * a;
        double deg = this.centerDegPerSecond * a + Math.max(0.0, this.maxDegPerSecond - this.centerDegPerSecond) * curve;
        return Math.copySign(Math.toRadians(deg), x);
    }
}
