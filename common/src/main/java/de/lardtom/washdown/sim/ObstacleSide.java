package de.lardtom.washdown.sim;

public enum ObstacleSide {
    FRONT("F", 0.0, -1.0),
    RIGHT("R", 1.0, 0.0),
    BACK("B", 0.0, 1.0),
    LEFT("L", -1.0, 0.0);

    private final String osd;
    private final double x;
    private final double z;

    ObstacleSide(String osd, double x, double z) {
        this.osd = osd;
        this.x = x;
        this.z = z;
    }

    public String osd() {
        return this.osd;
    }

    public double bodyX() {
        return this.x;
    }

    public double bodyZ() {
        return this.z;
    }
}
