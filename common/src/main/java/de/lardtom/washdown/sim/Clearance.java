package de.lardtom.washdown.sim;

public record Clearance(double front, double right, double back, double left) {
    public static final Clearance NONE = new Clearance(Environment.CLEAR, Environment.CLEAR, Environment.CLEAR, Environment.CLEAR);

    public static Clearance front(double distance) {
        return new Clearance(distance, Environment.CLEAR, Environment.CLEAR, Environment.CLEAR);
    }

    public double get(ObstacleSide side) {
        return switch (side) {
            case FRONT -> this.front;
            case RIGHT -> this.right;
            case BACK -> this.back;
            case LEFT -> this.left;
        };
    }

    public Clearance with(ObstacleSide side, double distance) {
        return new Clearance(side == ObstacleSide.FRONT ? distance : this.front, side == ObstacleSide.RIGHT ? distance : this.right,
                side == ObstacleSide.BACK ? distance : this.back, side == ObstacleSide.LEFT ? distance : this.left);
    }

    public double min() {
        return Math.min(Math.min(this.front, this.right), Math.min(this.back, this.left));
    }
}
