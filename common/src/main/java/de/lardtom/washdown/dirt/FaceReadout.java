package de.lardtom.washdown.dirt;

import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Locale;

public final class FaceReadout {
    public static final int BAR = 10;
    public static final int DRY_WARNING_SHARE = 4;
    public static final int MAX_KINDS = 2;
    public static final Reading NONE = new Reading(Foam.NONE, 0, 0L, 0L, false, List.of());

    public enum Foam {
        NONE,
        DWELL,
        READY,
        LOOSE
    }

    public enum Method {
        PRESSURE,
        WATER,
        FOAM;

        public String id() {
            return this.name().toLowerCase(Locale.ROOT);
        }
    }

    public record Share(DirtKind kind, int percent) {
    }

    public record Reading(Foam foam, int progress, long remainingTicks, long dryTicks, boolean drySoon, List<Share> dirt) {
        public boolean empty() {
            return this.foam == Foam.NONE && this.dirt.isEmpty();
        }
    }

    private FaceReadout() {
    }

    public static Reading read(@Nullable DirtFace face, int validCells, long now, CleaningSpeed speed) {
        if (face == null) {
            return NONE;
        }
        List<Share> dirt = shares(face, validCells);
        long elapsed = Math.max(0L, now - face.foamTick());
        if (face.foam() > 0) {
            int dwell = speed.dwellTicks();
            if (elapsed < dwell) {
                return new Reading(Foam.DWELL, progress(elapsed, dwell), dwell - elapsed, 0L, false, dirt);
            }
            long dryIn = Math.max(0L, (long) dwell + speed.dryTicks() - elapsed);
            return new Reading(Foam.READY, 100, 0L, dryIn, dryIn <= speed.dryTicks() / DRY_WARNING_SHARE, dirt);
        }
        if (face.loosened() && elapsed <= speed.looseTicks()) {
            return new Reading(Foam.LOOSE, 0, speed.looseTicks() - elapsed, 0L, false, dirt);
        }
        return dirt.isEmpty() ? NONE : new Reading(Foam.NONE, 0, 0L, 0L, false, dirt);
    }

    static List<Share> shares(DirtFace face, int validCells) {
        int[] sums = new int[DirtKind.values().length];
        for (int i = 0; i < DirtFace.CELLS; i++) {
            int amount = face.amount(i);
            if (amount > 0) {
                sums[face.kind(i).ordinal()] += amount;
            }
        }
        int first = -1;
        int second = -1;
        for (int k = 0; k < sums.length; k++) {
            if (sums[k] <= 0) {
                continue;
            }
            if (first < 0 || sums[k] > sums[first]) {
                second = first;
                first = k;
            } else if (second < 0 || sums[k] > sums[second]) {
                second = k;
            }
        }
        if (first < 0) {
            return List.of();
        }
        DirtKind[] kinds = DirtKind.values();
        Share top = new Share(kinds[first], percent(sums[first], validCells));
        return second < 0 ? List.of(top) : List.of(top, new Share(kinds[second], percent(sums[second], validCells)));
    }

    public static int percent(int units, int validCells) {
        if (units <= 0) {
            return 0;
        }
        int cells = validCells <= 0 ? DirtFace.CELLS : Math.min(validCells, DirtFace.CELLS);
        long full = (long) cells * DirtFace.MAX_AMOUNT;
        return (int) Math.clamp((units * 100L + full - 1) / full, 1L, 100L);
    }

    public static int progress(long elapsed, int total) {
        if (total <= 0) {
            return 100;
        }
        return (int) Math.clamp(Math.max(0L, elapsed) * 100L / total, 0L, elapsed < total ? 99L : 100L);
    }

    public static String bar(int percent) {
        int p = Math.clamp(percent, 0, 100);
        int filled = (p * BAR + 50) / 100;
        if (p > 0 && filled == 0) {
            filled = 1;
        }
        return "[" + "#".repeat(filled) + "-".repeat(BAR - filled) + "]";
    }

    public static String clock(long ticks) {
        long seconds = (Math.max(0L, ticks) + CleaningSpeed.TICKS_PER_SECOND - 1) / CleaningSpeed.TICKS_PER_SECOND;
        if (seconds >= 3600L) {
            return String.format(Locale.ROOT, "%d:%02d:%02d", seconds / 3600L, seconds / 60L % 60L, seconds % 60L);
        }
        return String.format(Locale.ROOT, "%d:%02d", seconds / 60L, seconds % 60L);
    }

    public static Method method(DirtKind kind) {
        return switch (kind) {
            case DIRT, SOOT -> Method.WATER;
            case MOSS -> Method.PRESSURE;
            case ALGAE, LIME, RUST -> Method.FOAM;
        };
    }
}
