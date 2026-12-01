package de.lardtom.washdown.client.config;

import org.jspecify.annotations.Nullable;

public enum HighlightColor {
    WHITE("white", 0xFFFFFF),
    RED("red", 0xFF2A2A),
    GREEN("green", 0x2AFF4A),
    BLUE("blue", 0x2A7DFF);

    public static final HighlightColor DEFAULT = WHITE;
    private static final HighlightColor[] VALUES = values();

    private final String id;
    private final int rgb;

    HighlightColor(String id, int rgb) {
        this.id = id;
        this.rgb = rgb;
    }

    public String id() {
        return this.id;
    }

    public int rgb() {
        return this.rgb;
    }

    public String translationKey() {
        return "washdown.highlight.color." + this.id;
    }

    public HighlightColor next() {
        return VALUES[(this.ordinal() + 1) % VALUES.length];
    }

    public static HighlightColor byId(@Nullable String id) {
        for (HighlightColor color : VALUES) {
            if (color.id.equals(id)) {
                return color;
            }
        }
        return DEFAULT;
    }
}
