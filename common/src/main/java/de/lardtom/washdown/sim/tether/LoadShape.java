package de.lardtom.washdown.sim.tether;

public record LoadShape(double halfX, double halfZ, double below, double above, double cda) {
    public static final LoadShape HOOK = new LoadShape(0.12, 0.12, 0.11, 0.25, 0.02);
    public static final LoadShape CONTAINER = new LoadShape(0.4375, 0.4375, 0.80, 0.05, 0.66 * 1.05);

    public double[] box(double x, double y, double z, double[] out) {
        out[0] = x - this.halfX;
        out[1] = y - this.below;
        out[2] = z - this.halfZ;
        out[3] = x + this.halfX;
        out[4] = y + this.above;
        out[5] = z + this.halfZ;
        return out;
    }
}
