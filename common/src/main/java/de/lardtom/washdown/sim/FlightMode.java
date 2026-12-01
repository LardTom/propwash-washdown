package de.lardtom.washdown.sim;

public enum FlightMode {
    POSITION("P"),
    ATTITUDE("A");

    private final String osd;

    FlightMode(String osd) {
        this.osd = osd;
    }

    public String osd() {
        return this.osd;
    }

    public FlightMode next() {
        return this == POSITION ? ATTITUDE : POSITION;
    }

    public static FlightMode byId(int id) {
        return id == 1 ? ATTITUDE : POSITION;
    }
}
