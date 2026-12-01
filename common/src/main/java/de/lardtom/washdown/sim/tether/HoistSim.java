package de.lardtom.washdown.sim.tether;

import org.joml.Vector3d;

public final class HoistSim {
    public static final double GRAVITY = 9.81;
    public static final double AIR_DENSITY = 1.225;

    private final HoistSpec spec;
    private final Vector3d hook = new Vector3d();
    private final Vector3d hookVelocity = new Vector3d();
    private final Vector3d anchor = new Vector3d();
    private final Vector3d anchorVelocity = new Vector3d();
    private final Vector3d delta = new Vector3d();
    private final Vector3d normal = new Vector3d();
    private final Vector3d impulse = new Vector3d();
    private final Vector3d motion = new Vector3d();
    private final Vector3d force = new Vector3d();
    private final Vector3d forceSum = new Vector3d();
    private final Vector3d tickForce = new Vector3d();
    private final Vector3d filteredForce = new Vector3d();
    private final double[] box = new double[6];
    private final boolean[] blocked = new boolean[3];
    private double length;
    private double payloadMass;
    private LoadShape shape = LoadShape.HOOK;
    private boolean cut;
    private boolean slipping;
    private boolean grounded;
    private boolean taut;
    private boolean placed;
    private double tension;
    private double tensionSum;
    private double sumTime;
    private double tickTension;
    private double filteredTension;
    private int slipSteps;
    private int tickSlipSteps;

    public HoistSim(HoistSpec spec) {
        this.spec = spec;
        this.length = spec.minLength();
    }

    public HoistSpec spec() {
        return this.spec;
    }

    public void place(Vector3d hangPoint) {
        this.hook.set(hangPoint.x, hangPoint.y - this.length, hangPoint.z);
        this.hookVelocity.zero();
        this.placed = true;
    }

    public boolean placed() {
        return this.placed;
    }

    public void setHook(Vector3d position, Vector3d velocity) {
        this.hook.set(position);
        this.hookVelocity.set(velocity);
        this.placed = true;
    }

    public void setLength(double value) {
        this.length = clamp(value, this.spec.minLength(), this.spec.maxLength());
    }

    public void setPayload(double mass, LoadShape loadShape) {
        this.payloadMass = Math.max(0.0, mass);
        this.shape = loadShape == null ? LoadShape.HOOK : loadShape;
    }

    public void setCut(boolean value) {
        this.cut = value;
        if (value) {
            this.payloadMass = 0.0;
            this.shape = LoadShape.HOOK;
            this.tension = 0.0;
            this.taut = false;
            this.slipping = false;
        }
    }

    public void beginTick() {
        this.forceSum.zero();
        this.tensionSum = 0.0;
        this.sumTime = 0.0;
        this.slipSteps = 0;
    }

    public void endTick() {
        if (this.sumTime > 0.0) {
            this.tickTension = this.tensionSum / this.sumTime;
            this.tickForce.set(this.forceSum).div(this.sumTime);
        } else {
            this.tickTension = 0.0;
            this.tickForce.zero();
        }
        this.tickSlipSteps = this.slipSteps;
    }

    public void step(Carrier carrier, Obstacles obstacles, double winch, double h) {
        if (!this.placed) {
            this.place(carrier.hangPoint(this.anchor));
        }
        if (this.cut) {
            this.tension = 0.0;
            this.force.zero();
            this.accumulate(h);
            return;
        }
        this.winch(winch, h);
        double mass = this.totalMass();
        this.hookVelocity.y -= GRAVITY * h;
        double speed = this.hookVelocity.length();
        if (speed > 1.0e-6) {
            double drag = 0.5 * AIR_DENSITY * this.shape.cda() * speed * h / mass;
            this.hookVelocity.mul(Math.max(0.0, 1.0 - drag));
        }
        this.motion.set(this.hookVelocity).mul(h);
        this.shape.box(this.hook.x, this.hook.y, this.hook.z, this.box);
        obstacles.sweep(this.box, this.motion, this.blocked);
        this.grounded = false;
        if (this.blocked[1] && this.hookVelocity.y < 0.0) {
            this.grounded = true;
            double support = -this.hookVelocity.y;
            this.hookVelocity.y = 0.0;
            double horizontal = Math.hypot(this.hookVelocity.x, this.hookVelocity.z);
            if (horizontal > 1.0e-9) {
                double k = Math.max(0.0, 1.0 - this.spec.friction() * support / horizontal);
                this.hookVelocity.x *= k;
                this.hookVelocity.z *= k;
            }
        }
        if (this.blocked[0]) {
            this.hookVelocity.x = 0.0;
        }
        if (this.blocked[2]) {
            this.hookVelocity.z = 0.0;
        }
        carrier.hangPoint(this.anchor);
        carrier.hangVelocity(this.anchorVelocity);
        this.delta.set(this.hookVelocity).sub(this.anchorVelocity).mul(h).add(this.hook).sub(this.anchor);
        double distance = this.delta.length();
        this.tension = 0.0;
        this.force.zero();
        this.taut = false;
        boolean slip = false;
        if (distance > this.length && distance > 1.0e-9) {
            this.normal.set(this.delta).div(distance);
            double w = 1.0 / mass + carrier.inverseMassAt(this.normal);
            double j = (distance - this.length) / h / w;
            double jMax = this.spec.slipTension(GRAVITY) * h;
            if (j > jMax && this.length < this.spec.maxLength() - 1.0e-9) {
                j = jMax;
                slip = true;
            }
            this.hookVelocity.fma(-j / mass, this.normal);
            this.impulse.set(this.normal).mul(j);
            this.force.set(this.impulse).div(h);
            carrier.applyForceAtHang(this.force, h);
            this.tension = j / h;
            this.taut = true;
        }
        this.slipping = slip;
        if (slip) {
            this.slipSteps++;
        }
        this.motion.set(this.hookVelocity).mul(h);
        this.shape.box(this.hook.x, this.hook.y, this.hook.z, this.box);
        obstacles.sweep(this.box, this.motion, this.blocked);
        this.hook.add(this.motion);
        if (this.blocked[0]) {
            this.hookVelocity.x = 0.0;
        }
        if (this.blocked[1]) {
            this.hookVelocity.y = Math.max(0.0, this.hookVelocity.y);
        }
        if (this.blocked[2]) {
            this.hookVelocity.z = 0.0;
        }
        if (slip) {
            carrier.hangPoint(this.anchor);
            carrier.hangVelocity(this.anchorVelocity);
            this.anchor.fma(h, this.anchorVelocity);
            this.length = Math.min(this.spec.maxLength(), Math.max(this.length, this.hook.distance(this.anchor)));
        }
        this.accumulate(h);
    }

    private void winch(double command, double h) {
        if (command == 0.0) {
            return;
        }
        double rate = this.spec.speed();
        if (command < 0.0 && this.length - this.spec.minLength() < this.spec.fineZone()) {
            rate = Math.min(rate, this.spec.fineSpeed());
        }
        this.length = clamp(this.length + command * rate * h, this.spec.minLength(), this.spec.maxLength());
    }

    private void accumulate(double h) {
        this.forceSum.fma(h, this.force);
        this.tensionSum += this.tension * h;
        this.sumTime += h;
        double k = 1.0 - Math.exp(-h / 0.25);
        this.filteredForce.lerp(this.force, k);
        this.filteredTension += (this.tension - this.filteredTension) * k;
    }

    public double totalMass() {
        return this.spec.hookMass() + this.payloadMass;
    }

    public double payloadMass() {
        return this.payloadMass;
    }

    public LoadShape shape() {
        return this.shape;
    }

    public Vector3d hook() {
        return this.hook;
    }

    public Vector3d hookVelocity() {
        return this.hookVelocity;
    }

    public double length() {
        return this.length;
    }

    public double payoutLength() {
        return this.length - this.spec.minLength();
    }

    public boolean cut() {
        return this.cut;
    }

    public boolean slipping() {
        return this.slipping;
    }

    public boolean slippedThisTick() {
        return this.tickSlipSteps > 0;
    }

    public boolean grounded() {
        return this.grounded;
    }

    public boolean taut() {
        return this.taut;
    }

    public double tension() {
        return this.tension;
    }

    public double tickTension() {
        return this.tickTension;
    }

    public Vector3d tickForce() {
        return this.tickForce;
    }

    public double filteredTension() {
        return this.filteredTension;
    }

    public Vector3d filteredForce() {
        return this.filteredForce;
    }

    public double energy() {
        double m = this.totalMass();
        return 0.5 * m * this.hookVelocity.lengthSquared() + m * GRAVITY * this.hook.y;
    }

    private static double clamp(double v, double lo, double hi) {
        return v < lo ? lo : Math.min(v, hi);
    }
}
