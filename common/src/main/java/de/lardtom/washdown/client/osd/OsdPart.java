package de.lardtom.washdown.client.osd;

import org.jspecify.annotations.Nullable;

public enum OsdPart {
    STATUS("status", 0),
    FLIGHT("flight", 13),
    DIST("dist", 12),
    WATER("water", 11),
    JOB("job", 10),
    WARNINGS("warnings", 2),
    LOOK("look", 9);

    public static final int DEFAULT_COL = OsdGrid.COLS / 2;
    public static final int LOOK_ABOVE_ROW = 6;

    private static final OsdPart[] VALUES = values();

    private final String id;
    private final int defaultRow;

    OsdPart(String id, int defaultRow) {
        this.id = id;
        this.defaultRow = defaultRow;
    }

    public int defaultCol() {
        return DEFAULT_COL;
    }

    public int defaultRow() {
        return this.defaultRow;
    }

    public String id() {
        return this.id;
    }

    public String nameKey() {
        return "washdown.osd.part." + this.id;
    }

    public static @Nullable OsdPart byId(@Nullable String id) {
        for (OsdPart part : VALUES) {
            if (part.id.equals(id)) {
                return part;
            }
        }
        return null;
    }
}
