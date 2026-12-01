package de.lardtom.washdown.sim.water;

public final class WaterPhysics {
    public static final double DENSITY = 1000.0;
    public static final double RECOIL = 0.22;
    public static final double HEIGHT_BAR_PER_M = 0.1;
    public static final double LINE_LOSS = 12.0 / (30.0 * 30.0 * 30.0);
    public static final double VELOCITY_COEFFICIENT = 0.95;
    public static final double HOSE_KG_PER_M = 0.14;
    public static final int PUMP_DEFAULT = 70;
    public static final int PUMP_MIN = 20;
    public static final int PUMP_MAX = 250;
    public static final int PUMP_STEP = 5;

    private WaterPhysics() {
    }

    public record Flow(double litersPerMinute, double bar, boolean limited) {
        public static final Flow NONE = new Flow(0.0, 0.0, false);
    }

    public static double lineLoss(double litersPerMinute, double hoseMeters) {
        return LINE_LOSS * litersPerMinute * litersPerMinute * hoseMeters;
    }

    public static double pumpNeed(SprayMode mode, double heightMeters, double hoseMeters) {
        return mode.bar() + heightMeters * HEIGHT_BAR_PER_M + lineLoss(mode.flow(), hoseMeters);
    }

    public static Flow solve(SprayMode mode, double pumpBar, double heightMeters, double hoseMeters) {
        if (!mode.active()) {
            return Flow.NONE;
        }
        if (pumpNeed(mode, heightMeters, hoseMeters) <= pumpBar) {
            return new Flow(mode.flow(), mode.bar(), false);
        }
        double available = pumpBar - heightMeters * HEIGHT_BAR_PER_M;
        if (available <= 0.0) {
            return new Flow(0.0, 0.0, true);
        }
        double bar = available / (1.0 + lineLoss(mode.flow(), hoseMeters) / mode.bar());
        return new Flow(mode.flow() * Math.sqrt(bar / mode.bar()), bar, true);
    }

    public static double recoil(double litersPerMinute, double bar) {
        return bar <= 0.0 || litersPerMinute <= 0.0 ? 0.0 : RECOIL * litersPerMinute * Math.sqrt(bar);
    }

    public static double exitSpeed(double bar) {
        return bar <= 0.0 ? 0.0 : VELOCITY_COEFFICIENT * Math.sqrt(2.0 * bar * 1.0e5 / DENSITY);
    }

    public static double stagnationBar(double speed) {
        return 0.5 * DENSITY * speed * speed / 1.0e5;
    }

    public static double kilogramsPerSecond(double litersPerMinute) {
        return litersPerMinute / 60.0;
    }
}
