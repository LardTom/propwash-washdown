package de.lardtom.washdown.sim.water;

import org.joml.Vector3d;
import org.joml.Vector3dc;

import java.util.Random;

public final class JetSim {
    public static final double STEP = 0.001;
    public static final double MAX_AGE = 1.6;
    public static final double MAX_RANGE = 16.0;
    public static final double CHECK_DISTANCE = 0.4;
    public static final int MAX_PACKETS = 768;
    public static final double COHERENT_DRAG = 0.02;
    public static final double FOAM_DRAG = 1.6;
    public static final double GRAVITY = 9.81;
    public static final double MIST_SPEED = 0.6;
    public static final int AIR_EVERY = 4;
    public static final double MIST_LOSS = 0.08;

    public interface World {
        Contact trace(double x0, double y0, double z0, double x1, double y1, double z1);
    }

    public record Contact(double fraction, double nx, double ny, double nz, Object tag) {
    }

    public record Impact(double x, double y, double z, double nx, double ny, double nz, Object tag, double radius, double waterKg,
                         double impactBar, double angleCos, boolean foam, double speed, double distance) {
    }

    public interface Sink {
        void hit(Impact impact);
    }

    public interface Visitor {
        void packet(double x, double y, double z, double vx, double vy, double vz, boolean broken, boolean foam, double waterKg, double travel);
    }

    private final double[] px = new double[MAX_PACKETS];
    private final double[] py = new double[MAX_PACKETS];
    private final double[] pz = new double[MAX_PACKETS];
    private final double[] vx = new double[MAX_PACKETS];
    private final double[] vy = new double[MAX_PACKETS];
    private final double[] vz = new double[MAX_PACKETS];
    private final double[] ox = new double[MAX_PACKETS];
    private final double[] oy = new double[MAX_PACKETS];
    private final double[] oz = new double[MAX_PACKETS];
    private final double[] cx = new double[MAX_PACKETS];
    private final double[] cy = new double[MAX_PACKETS];
    private final double[] cz = new double[MAX_PACKETS];
    private final double[] ax = new double[MAX_PACKETS];
    private final double[] ay = new double[MAX_PACKETS];
    private final double[] az = new double[MAX_PACKETS];
    private final double[] mass = new double[MAX_PACKETS];
    private final double[] age = new double[MAX_PACKETS];
    private final double[] wait = new double[MAX_PACKETS];
    private final double[] travel = new double[MAX_PACKETS];
    private final double[] breakAt = new double[MAX_PACKETS];
    private final double[] drag = new double[MAX_PACKETS];
    private final double[] scatter = new double[MAX_PACKETS];
    private final double[] spot = new double[MAX_PACKETS];
    private final double[] spread = new double[MAX_PACKETS];
    private final boolean[] broken = new boolean[MAX_PACKETS];
    private final boolean[] foam = new boolean[MAX_PACKETS];
    private final Random random;
    private final Vector3d air = new Vector3d();
    private final Vector3d dir = new Vector3d();
    private final Vector3d side = new Vector3d();
    private final Vector3d up = new Vector3d();
    private final Vector3d kick = new Vector3d();
    private int count;
    private double emitted;
    private double landed;

    public JetSim(long seed) {
        this.random = new Random(seed);
    }

    public int count() {
        return this.count;
    }

    public double emittedKg() {
        return this.emitted;
    }

    public double landedKg() {
        return this.landed;
    }

    public void clear() {
        this.count = 0;
    }

    public void emit(Vector3dc origin, Vector3dc direction, Vector3dc right, Vector3dc carrierVelocity, double bar, double litersPerMinute,
                     Nozzle nozzle, boolean foamOn, int packets, double dt) {
        if (bar <= 0.0 || litersPerMinute <= 0.0 || packets <= 0) {
            return;
        }
        double speed = WaterPhysics.exitSpeed(bar);
        double each = WaterPhysics.kilogramsPerSecond(litersPerMinute) * dt / packets;
        this.side.set(right).normalize();
        this.up.set(this.side).cross(direction).normalize();
        double cone = Math.toRadians(nozzle.coneDeg());
        double fan = Math.toRadians(nozzle.fanDeg());
        for (int k = 0; k < packets; k++) {
            if (this.count >= MAX_PACKETS) {
                return;
            }
            int i = this.count++;
            this.dir.set(direction).normalize();
            if (fan > 0.0) {
                double yaw = (this.random.nextDouble() * 2.0 - 1.0) * fan;
                this.dir.rotateAxis(yaw, this.up.x, this.up.y, this.up.z);
            }
            double phase = this.random.nextDouble() * Math.PI * 2.0;
            double tilt = nozzle == Nozzle.ROTOR ? cone : cone * Math.sqrt(this.random.nextDouble());
            this.kick.set(this.side).mul(Math.cos(phase)).fma(Math.sin(phase), this.up);
            this.dir.mul(Math.cos(tilt)).fma(Math.sin(tilt), this.kick).normalize();
            this.px[i] = origin.x();
            this.py[i] = origin.y();
            this.pz[i] = origin.z();
            this.ox[i] = origin.x();
            this.oy[i] = origin.y();
            this.oz[i] = origin.z();
            this.cx[i] = origin.x();
            this.cy[i] = origin.y();
            this.cz[i] = origin.z();
            this.vx[i] = this.dir.x * speed + carrierVelocity.x();
            this.vy[i] = this.dir.y * speed + carrierVelocity.y();
            this.vz[i] = this.dir.z * speed + carrierVelocity.z();
            this.ax[i] = 0.0;
            this.ay[i] = 0.0;
            this.az[i] = 0.0;
            this.mass[i] = each;
            this.age[i] = 0.0;
            this.wait[i] = (k + this.random.nextDouble()) / packets * dt;
            this.travel[i] = 0.0;
            this.breakAt[i] = nozzle.breakup() * (0.85 + 0.3 * this.random.nextDouble());
            this.drag[i] = nozzle.dropletDrag() * (foamOn ? FOAM_DRAG : 1.0);
            this.scatter[i] = nozzle.scatter();
            this.spot[i] = nozzle.spot();
            this.spread[i] = nozzle.spread();
            this.broken[i] = false;
            this.foam[i] = foamOn;
            this.emitted += each;
        }
    }

    public void step(double dt, World world, AirField field, Sink sink) {
        int steps = Math.max(1, (int) Math.round(dt / STEP));
        double h = dt / steps;
        int i = 0;
        while (i < this.count) {
            if (this.advance(i, steps, h, world, field, sink)) {
                i++;
            } else {
                this.remove(i);
            }
        }
    }

    private boolean advance(int i, int steps, double h, World world, AirField field, Sink sink) {
        for (int s = 0; s < steps; s++) {
            if (this.wait[i] > 0.0) {
                this.wait[i] -= h;
                continue;
            }
            this.age[i] += h;
            if (s % AIR_EVERY == 0) {
                field.velocity(this.px[i], this.py[i], this.pz[i], this.air);
                this.ax[i] = this.air.x;
                this.ay[i] = this.air.y;
                this.az[i] = this.air.z;
            }
            double rx = this.vx[i] - this.ax[i];
            double ry = this.vy[i] - this.ay[i];
            double rz = this.vz[i] - this.az[i];
            double rel = Math.sqrt(rx * rx + ry * ry + rz * rz);
            double c = this.broken[i] ? this.drag[i] : COHERENT_DRAG * (this.foam[i] ? FOAM_DRAG : 1.0);
            double k = Math.min(0.9, c * rel * h);
            this.vx[i] -= k * rx;
            this.vy[i] -= k * ry;
            this.vz[i] -= k * rz;
            this.vy[i] -= GRAVITY * h;
            double speed = Math.sqrt(this.vx[i] * this.vx[i] + this.vy[i] * this.vy[i] + this.vz[i] * this.vz[i]);
            this.px[i] += this.vx[i] * h;
            this.py[i] += this.vy[i] * h;
            this.pz[i] += this.vz[i] * h;
            this.travel[i] += speed * h;
            if (!this.broken[i] && this.travel[i] >= this.breakAt[i]) {
                this.broken[i] = true;
                this.breakUp(i, speed);
            }
            double mx = this.px[i] - this.cx[i];
            double my = this.py[i] - this.cy[i];
            double mz = this.pz[i] - this.cz[i];
            boolean lastStep = s == steps - 1;
            if (mx * mx + my * my + mz * mz >= CHECK_DISTANCE * CHECK_DISTANCE || lastStep) {
                Contact contact = world.trace(this.cx[i], this.cy[i], this.cz[i], this.px[i], this.py[i], this.pz[i]);
                if (contact != null) {
                    this.impact(i, contact, sink);
                    return false;
                }
                this.cx[i] = this.px[i];
                this.cy[i] = this.py[i];
                this.cz[i] = this.pz[i];
            }
            double ddx = this.px[i] - this.ox[i];
            double ddy = this.py[i] - this.oy[i];
            double ddz = this.pz[i] - this.oz[i];
            if (this.age[i] > MAX_AGE || ddx * ddx + ddy * ddy + ddz * ddz > MAX_RANGE * MAX_RANGE || this.broken[i] && speed < MIST_SPEED) {
                return false;
            }
        }
        return true;
    }

    private void breakUp(int i, double speed) {
        double gx = this.random.nextGaussian();
        double gy = this.random.nextGaussian();
        double gz = this.random.nextGaussian();
        double inv = speed > 1.0e-9 ? 1.0 / speed : 0.0;
        double ux = this.vx[i] * inv;
        double uy = this.vy[i] * inv;
        double uz = this.vz[i] * inv;
        double along = gx * ux + gy * uy + gz * uz;
        gx -= along * ux;
        gy -= along * uy;
        gz -= along * uz;
        double amount = this.scatter[i] * speed;
        this.vx[i] += gx * amount;
        this.vy[i] += gy * amount;
        this.vz[i] += gz * amount;
    }

    private void impact(int i, Contact contact, Sink sink) {
        double f = Math.max(0.0, Math.min(1.0, contact.fraction()));
        double x = this.cx[i] + (this.px[i] - this.cx[i]) * f;
        double y = this.cy[i] + (this.py[i] - this.cy[i]) * f;
        double z = this.cz[i] + (this.pz[i] - this.cz[i]) * f;
        double speed = Math.sqrt(this.vx[i] * this.vx[i] + this.vy[i] * this.vy[i] + this.vz[i] * this.vz[i]);
        double cos = speed > 1.0e-9 ? Math.abs(this.vx[i] * contact.nx() + this.vy[i] * contact.ny() + this.vz[i] * contact.nz()) / speed : 0.0;
        double distance = Math.sqrt((x - this.ox[i]) * (x - this.ox[i]) + (y - this.oy[i]) * (y - this.oy[i]) + (z - this.oz[i]) * (z - this.oz[i]));
        double radius = this.spot[i] + this.spread[i] * Math.max(0.0, this.travel[i] - this.breakAt[i] * 0.5);
        double water = this.broken[i] ? this.mass[i] * Math.exp(-MIST_LOSS * Math.max(0.0, this.travel[i] - this.breakAt[i])) : this.mass[i];
        this.landed += water;
        sink.hit(new Impact(x, y, z, contact.nx(), contact.ny(), contact.nz(), contact.tag(), radius, water,
                WaterPhysics.stagnationBar(speed), cos, this.foam[i], speed, distance));
    }

    private void remove(int i) {
        int last = --this.count;
        if (i == last) {
            return;
        }
        this.px[i] = this.px[last];
        this.py[i] = this.py[last];
        this.pz[i] = this.pz[last];
        this.vx[i] = this.vx[last];
        this.vy[i] = this.vy[last];
        this.vz[i] = this.vz[last];
        this.ox[i] = this.ox[last];
        this.oy[i] = this.oy[last];
        this.oz[i] = this.oz[last];
        this.cx[i] = this.cx[last];
        this.cy[i] = this.cy[last];
        this.cz[i] = this.cz[last];
        this.ax[i] = this.ax[last];
        this.ay[i] = this.ay[last];
        this.az[i] = this.az[last];
        this.mass[i] = this.mass[last];
        this.age[i] = this.age[last];
        this.wait[i] = this.wait[last];
        this.travel[i] = this.travel[last];
        this.breakAt[i] = this.breakAt[last];
        this.drag[i] = this.drag[last];
        this.scatter[i] = this.scatter[last];
        this.spot[i] = this.spot[last];
        this.spread[i] = this.spread[last];
        this.broken[i] = this.broken[last];
        this.foam[i] = this.foam[last];
    }

    public void visit(Visitor visitor) {
        for (int i = 0; i < this.count; i++) {
            if (this.wait[i] <= 0.0) {
                visitor.packet(this.px[i], this.py[i], this.pz[i], this.vx[i], this.vy[i], this.vz[i], this.broken[i], this.foam[i], this.mass[i],
                        this.travel[i]);
            }
        }
    }
}
