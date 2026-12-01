package de.lardtom.washdown.dirt;

public final class Removal {
    public static final double MOSS_THRESHOLD_BAR = 23.0;
    public static final double MOSS_FULL_BAR = 36.0;
    public static final double FOAM_PER_KG = 7.5;
    public static final double RINSE_FOAM_PER_KG = 2.8125;
    public static final double RUNOFF_SHARE = 0.3;
    public static final int RUNOFF_CAP = 5;
    public static final int DWELL_SECONDS = 960;
    public static final int FOAM_DRY_SECONDS = 9600;
    public static final int LOOSE_SECONDS = 960;

    private Removal() {
    }

    public static double effectiveBar(double impactBar, double angleCos) {
        return Math.max(0.0, impactBar) * Math.min(1.0, Math.abs(angleCos));
    }

    public static double wettedKg(double waterKg, double angleCos) {
        return Math.max(0.0, waterKg) * (0.4 + 0.6 * Math.min(1.0, Math.abs(angleCos)));
    }

    public static double rate(DirtKind kind, double bar, boolean activated) {
        double p = Math.max(0.0, bar);
        return switch (kind) {
            case DIRT -> 67.1875 * (0.4 + 0.6 * Math.min(1.0, p / 100.0));
            case SOOT -> 18.125 * (0.7 + 0.3 * Math.min(1.0, p / 100.0));
            case MOSS -> activated ? 27.5 * (0.85 + 0.15 * Math.min(1.0, p / 100.0)) : 13.375 * moss(p);
            case ALGAE -> activated ? 32.6875 * (0.85 + 0.15 * Math.min(1.0, p / 100.0)) : 0.84375 * (0.8 + 0.2 * Math.min(1.0, p / 100.0));
            case LIME -> activated ? 30.0625 : 0.0;
            case RUST -> activated ? 40.4375 * (0.6 + 0.4 * Math.min(1.25, p / 120.0)) : 1.125 * (0.5 + 0.5 * Math.min(1.25, p / 120.0));
        };
    }

    static double moss(double p) {
        if (p < MOSS_THRESHOLD_BAR) {
            double t = p / MOSS_THRESHOLD_BAR;
            return 0.02 + 0.06 * t * t;
        }
        if (p < MOSS_FULL_BAR) {
            double t = (p - MOSS_THRESHOLD_BAR) / (MOSS_FULL_BAR - MOSS_THRESHOLD_BAR);
            return 0.08 + 0.92 * t * t * (3.0 - 2.0 * t);
        }
        return 1.0 + 0.15 * Math.min(1.0, (p - MOSS_FULL_BAR) / 80.0);
    }

    public static double unitsPerKg(DirtKind kind, double impactBar, double angleCos, boolean activated) {
        return rate(kind, effectiveBar(impactBar, angleCos), activated) * (0.4 + 0.6 * Math.min(1.0, Math.abs(angleCos)));
    }
}
