package de.lardtom.washdown.client.render;

import java.util.List;

public final class DroneModels {
    public static final String BODY = "wd4_body";
    public static final String PROP_CW = "wd4_prop_cw";
    public static final String PROP_CCW = "wd4_prop_ccw";
    public static final String PROP_BLUR = "wd4_prop_blur";
    public static final String LANCE = "wd4_lance";
    public static final List<String> ALL = List.of(BODY, PROP_CW, PROP_CCW, PROP_BLUR, LANCE);

    private DroneModels() {
    }

    public static String prop(int spin, boolean blur) {
        if (blur) {
            return PROP_BLUR;
        }
        return spin > 0 ? PROP_CCW : PROP_CW;
    }
}
