package de.lardtom.washdown.dirt;

import org.jspecify.annotations.Nullable;

import java.util.Locale;

public enum DirtKind {
    DIRT("dirt", 0x6B4A2C),
    SOOT("soot", 0x2A2A2E),
    MOSS("moss", 0x4C6E2A),
    ALGAE("algae", 0x3A7A44),
    LIME("lime", 0xD2CFC2),
    RUST("rust", 0x9A4A1E);

    public static final int STAGES = 4;
    private static final DirtKind[] VALUES = values();

    private final String id;
    private final int color;

    DirtKind(String id, int color) {
        this.id = id;
        this.color = color;
    }

    public String id() {
        return this.id;
    }

    public int color() {
        return this.color;
    }

    public int code() {
        return this.ordinal();
    }

    public String langKey() {
        return "washdown.dirt.kind." + this.id;
    }

    public boolean chemical() {
        return this == ALGAE || this == LIME || this == RUST;
    }

    public DirtKind runoffKind() {
        return this == MOSS ? DIRT : this;
    }

    public static DirtKind byCode(int code) {
        return code >= 0 && code < VALUES.length ? VALUES[code] : DIRT;
    }

    public static @Nullable DirtKind byId(String id) {
        String key = id.toLowerCase(Locale.ROOT);
        for (DirtKind kind : VALUES) {
            if (kind.id.equals(key)) {
                return kind;
            }
        }
        return null;
    }

    public static int stage(int amount) {
        return Math.min(STAGES - 1, Math.max(0, amount) / 4);
    }
}
