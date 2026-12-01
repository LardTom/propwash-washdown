package de.lardtom.washdown.dirt;

public record CleaningSpeed(int level, double factor, int dwellTicks, int looseTicks, int dryTicks) {
    public static final int MIN = -5;
    public static final int MAX = 5;
    public static final int REALISTIC = 0;
    public static final int REFERENCE = 4;
    public static final int ARCADE = 5;
    public static final int TICKS_PER_SECOND = 20;
    private static final CleaningSpeed[] LEVELS = new CleaningSpeed[MAX - MIN + 1];

    static {
        for (int level = MIN; level <= MAX; level++) {
            LEVELS[level - MIN] = new CleaningSpeed(level, factor(level), ticks(Removal.DWELL_SECONDS, level), ticks(Removal.LOOSE_SECONDS, level),
                    ticks(Removal.FOAM_DRY_SECONDS, level));
        }
    }

    public static int clamp(int level) {
        return Math.clamp(level, MIN, MAX);
    }

    public static double factor(int level) {
        return Math.scalb(1.0, clamp(level));
    }

    public static int ticks(double realisticSeconds, int level) {
        double ticks = realisticSeconds * TICKS_PER_SECOND / factor(level);
        if (!(ticks >= 1.0)) {
            return 1;
        }
        return ticks >= Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) Math.round(ticks);
    }

    public static CleaningSpeed of(int level) {
        return LEVELS[clamp(level) - MIN];
    }

    public static CleaningSpeed reference() {
        return of(REFERENCE);
    }

    public static String label(int level) {
        int clamped = clamp(level);
        return clamped > 0 ? "+" + clamped : Integer.toString(clamped);
    }

    public double seconds(double realisticSeconds) {
        return realisticSeconds / this.factor;
    }
}
