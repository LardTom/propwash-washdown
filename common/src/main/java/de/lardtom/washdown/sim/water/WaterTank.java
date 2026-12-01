package de.lardtom.washdown.sim.water;

public final class WaterTank {
    private int limit;
    private double liters;
    private double used;

    public WaterTank(int limit) {
        this.limit = Math.max(0, limit);
        this.liters = this.limit;
    }

    public void setLimit(int value) {
        int next = Math.max(0, value);
        if (next != this.limit && this.limit == 0) {
            this.liters = next;
        }
        this.limit = next;
        this.liters = Math.min(this.liters, this.limit);
    }

    public void setLiters(double value) {
        this.liters = Math.max(0.0, Math.min(this.limit, value));
    }

    public double draw(double wanted) {
        if (wanted <= 0.0) {
            return 0.0;
        }
        if (this.limit == 0) {
            this.used += wanted;
            return wanted;
        }
        double drawn = Math.min(wanted, this.liters);
        this.liters -= drawn;
        this.used += drawn;
        return drawn;
    }

    public void refill() {
        this.liters = this.limit;
    }

    public boolean unlimited() {
        return this.limit == 0;
    }

    public boolean empty() {
        return this.limit > 0 && this.liters <= 1.0e-6;
    }

    public int limit() {
        return this.limit;
    }

    public double liters() {
        return this.unlimited() ? Double.POSITIVE_INFINITY : this.liters;
    }

    public double stored() {
        return this.liters;
    }

    public double used() {
        return this.used;
    }

    public void setUsed(double value) {
        this.used = Math.max(0.0, value);
    }
}
