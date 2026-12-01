package de.lardtom.washdown.sim.water;

public enum SprayStage {
    OFF("OFF"),
    NORMAL("NORM"),
    HIGH("HIGH");

    private final String osd;

    SprayStage(String osd) {
        this.osd = osd;
    }

    public String osd() {
        return this.osd;
    }

    public static SprayStage of(boolean spray, boolean high) {
        return high ? HIGH : spray ? NORMAL : OFF;
    }
}
