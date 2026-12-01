package de.lardtom.washdown.sim.water;

import de.lardtom.washdown.sim.CopterSim;
import de.lardtom.washdown.sim.ExternalLoad;
import de.lardtom.washdown.sim.FramePoint;
import de.lardtom.washdown.sim.Wrench;
import de.lardtom.washdown.sim.tether.Obstacles;
import org.joml.Vector3d;
import org.joml.Vector3dc;

import java.util.Arrays;

public final class HoseChain implements ExternalLoad {
    public static final int LINKS = 20;
    public static final double GRAVITY = 9.81;
    public static final double RADIUS = 0.012;
    public static final double PORT_STIFFNESS = 4000.0;
    public static final double PORT_DAMPING = 40.0;
    public static final double MAX_PORT_FORCE = 900.0;
    public static final double MAX_TAUT_FORCE = 2500.0;
    public static final double TAUT_GAIN = 0.2;
    public static final int ITERATIONS = 10;
    public static final double FRICTION = 0.6;
    public static final double DRAG = 0.5 * 1.225 * 1.2 * 0.016;
    public static final double TENSION_SECONDS = 0.25;
    public static final double LOOP_HEIGHT = 0.35;
    public static final double LOOP_STEP = 0.05;

    private final FramePoint port;
    private final int count = LINKS + 1;
    private final double[] x = new double[LINKS + 1];
    private final double[] y = new double[LINKS + 1];
    private final double[] z = new double[LINKS + 1];
    private final double[] vx = new double[LINKS + 1];
    private final double[] vy = new double[LINKS + 1];
    private final double[] vz = new double[LINKS + 1];
    private final double[] sx = new double[LINKS + 1];
    private final double[] sy = new double[LINKS + 1];
    private final double[] sz = new double[LINKS + 1];
    private final double[] lastX = new double[LINKS + 1];
    private final double[] lastY = new double[LINKS + 1];
    private final double[] lastZ = new double[LINKS + 1];
    private final boolean[] grounded = new boolean[LINKS + 1];
    private final Obstacles[] obstacles = new Obstacles[LINKS + 1];
    private final double[] box = new double[6];
    private final boolean[] blocked = new boolean[3];
    private final Vector3d anchor = new Vector3d();
    private final Vector3d portPos = new Vector3d();
    private final Vector3d portVel = new Vector3d();
    private final Vector3d motion = new Vector3d();
    private final Vector3d force = new Vector3d();
    private final Vector3d tautForce = new Vector3d();
    private final Vector3d forceSum = new Vector3d();
    private final Vector3d tickForce = new Vector3d();
    private final Vector3d previousPort = new Vector3d();
    private final Vector3d portStart = new Vector3d();
    private double sumTime;
    private double length = 30.0;
    private double segment = 1.5;
    private double nodeMass = 0.21;
    private double tension;
    private double tautSeconds;
    private boolean taut;
    private boolean attached;

    public HoseChain(FramePoint port) {
        this.port = port;
        Arrays.fill(this.obstacles, Obstacles.NONE);
    }

    public FramePoint port() {
        return this.port;
    }

    public void attach(Vector3dc anchorPoint, double hoseLength, Vector3dc portWorld) {
        this.anchor.set(anchorPoint);
        this.setLength(hoseLength);
        for (int i = 0; i < this.count; i++) {
            double t = i / (double) LINKS;
            this.x[i] = this.anchor.x + (portWorld.x() - this.anchor.x) * t;
            this.y[i] = this.anchor.y + (portWorld.y() - this.anchor.y) * t;
            this.z[i] = this.anchor.z + (portWorld.z() - this.anchor.z) * t;
            this.vx[i] = 0.0;
            this.vy[i] = 0.0;
            this.vz[i] = 0.0;
            this.grounded[i] = false;
        }
        this.previousPort.set(portWorld);
        this.snapshot();
        this.tension = 0.0;
        this.taut = false;
        this.tautSeconds = 0.0;
        this.force.zero();
        this.tickForce.zero();
        this.attached = true;
    }

    public void detach() {
        this.attached = false;
        this.force.zero();
        this.tautForce.zero();
        this.tickForce.zero();
        this.tension = 0.0;
        this.taut = false;
    }

    public boolean attached() {
        return this.attached;
    }

    public void setLength(double hoseLength) {
        this.length = Math.max(1.0, hoseLength);
        this.segment = this.length / LINKS;
        this.nodeMass = WaterPhysics.HOSE_KG_PER_M * this.segment;
    }

    public double length() {
        return this.length;
    }

    public Vector3dc anchor() {
        return this.anchor;
    }

    public void moveAnchor(Vector3dc point) {
        this.anchor.set(point);
        this.x[0] = point.x();
        this.y[0] = point.y();
        this.z[0] = point.z();
    }

    public void setObstacles(int node, Obstacles value) {
        this.obstacles[node] = value == null ? Obstacles.NONE : value;
    }

    public void setAllObstacles(Obstacles value) {
        Arrays.fill(this.obstacles, value == null ? Obstacles.NONE : value);
    }

    public void beginTick() {
        this.snapshot();
        this.forceSum.zero();
        this.sumTime = 0.0;
    }

    public void endTick() {
        if (this.sumTime > 0.0) {
            this.tickForce.set(this.forceSum).div(this.sumTime);
        }
    }

    private void snapshot() {
        System.arraycopy(this.x, 0, this.lastX, 0, this.count);
        System.arraycopy(this.y, 0, this.lastY, 0, this.count);
        System.arraycopy(this.z, 0, this.lastZ, 0, this.count);
    }

    @Override
    public void apply(CopterSim sim, double h, Wrench out) {
        if (!this.attached) {
            return;
        }
        sim.pointWorld(this.port, this.portPos);
        sim.pointVelocity(this.port, this.portVel);
        this.step(h, this.portPos, this.portVel);
        this.taut(sim, h);
        out.addWorld(this.port, this.force.x + this.tautForce.x, this.force.y + this.tautForce.y, this.force.z + this.tautForce.z);
        this.forceSum.fma(h, this.force).fma(h, this.tautForce);
        this.sumTime += h;
    }

    public void stepKinematic(double dt, Vector3dc portWorld) {
        if (!this.attached) {
            return;
        }
        int steps = Math.max(1, (int) Math.round(dt / CopterSim.STEP));
        double h = dt / steps;
        this.portStart.set(this.previousPort);
        this.portVel.set(portWorld).sub(this.portStart).div(dt);
        for (int s = 1; s <= steps; s++) {
            double t = s / (double) steps;
            this.portPos.set(this.portStart).lerp(portWorld, t);
            this.step(h, this.portPos, this.portVel);
            this.forceSum.fma(h, this.force);
            this.sumTime += h;
        }
        this.tautForce.zero();
        double d = this.portPos.distance(this.anchor);
        this.taut = d > this.length * 0.995;
        this.tautSeconds = this.taut ? this.tautSeconds + dt : 0.0;
    }

    private void taut(CopterSim sim, double h) {
        this.tautForce.zero();
        double dx = this.portPos.x - this.anchor.x;
        double dy = this.portPos.y - this.anchor.y;
        double dz = this.portPos.z - this.anchor.z;
        double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
        boolean pulled = false;
        if (d > this.length && d > 1.0e-6) {
            Vector3d n = new Vector3d(dx / d, dy / d, dz / d);
            double outward = this.portVel.dot(n);
            double w = sim.inverseMassAt(this.port, n);
            double j = (outward + TAUT_GAIN * (d - this.length) / h) / Math.max(1.0e-6, w);
            if (j > 0.0) {
                double f = Math.min(MAX_TAUT_FORCE, j / h);
                this.tautForce.set(n).mul(-f);
                pulled = true;
            }
        }
        this.taut = pulled || d > this.length * 0.995;
        this.tautSeconds = this.taut ? this.tautSeconds + h : 0.0;
    }

    public void step(double h, Vector3dc portWorld, Vector3dc portVelocity) {
        this.previousPort.set(portWorld);
        this.x[0] = this.anchor.x;
        this.y[0] = this.anchor.y;
        this.z[0] = this.anchor.z;
        int last = LINKS;
        double m = this.nodeMass;
        for (int i = 1; i < this.count; i++) {
            double ax = 0.0;
            double ay = -GRAVITY;
            double az = 0.0;
            if (i == last) {
                double fx = PORT_STIFFNESS * (portWorld.x() - this.x[i]) + PORT_DAMPING * (portVelocity.x() - this.vx[i]);
                double fy = PORT_STIFFNESS * (portWorld.y() - this.y[i]) + PORT_DAMPING * (portVelocity.y() - this.vy[i]);
                double fz = PORT_STIFFNESS * (portWorld.z() - this.z[i]) + PORT_DAMPING * (portVelocity.z() - this.vz[i]);
                double f = Math.sqrt(fx * fx + fy * fy + fz * fz);
                if (f > MAX_PORT_FORCE) {
                    double k = MAX_PORT_FORCE / f;
                    fx *= k;
                    fy *= k;
                    fz *= k;
                }
                this.force.set(-fx, -fy, -fz);
                ax += fx / m;
                ay += fy / m;
                az += fz / m;
            }
            this.vx[i] += ax * h;
            this.vy[i] += ay * h;
            this.vz[i] += az * h;
            double speed = Math.sqrt(this.vx[i] * this.vx[i] + this.vy[i] * this.vy[i] + this.vz[i] * this.vz[i]);
            if (speed > 1.0e-6) {
                double k = Math.max(0.0, 1.0 - DRAG * this.segment * speed * h / m);
                this.vx[i] *= k;
                this.vy[i] *= k;
                this.vz[i] *= k;
            }
            this.sx[i] = this.x[i];
            this.sy[i] = this.y[i];
            this.sz[i] = this.z[i];
            this.motion.set(this.vx[i] * h, this.vy[i] * h, this.vz[i] * h);
            this.sweep(i, this.motion);
            this.grounded[i] = this.blocked[1] && this.vy[i] <= 0.0;
            this.x[i] += this.motion.x;
            this.y[i] += this.motion.y;
            this.z[i] += this.motion.z;
        }
        double s = this.segment;
        double w = 1.0 / m;
        for (int it = 0; it < ITERATIONS; it++) {
            boolean forward = (it & 1) == 0;
            for (int k = 0; k < LINKS; k++) {
                int i = forward ? k : LINKS - 1 - k;
                int j = i + 1;
                double wi = i == 0 ? 0.0 : w;
                double dx = this.x[j] - this.x[i];
                double dy = this.y[j] - this.y[i];
                double dz = this.z[j] - this.z[i];
                double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
                if (dist <= s || dist < 1.0e-9) {
                    continue;
                }
                double corr = (dist - s) / (dist * (wi + w));
                this.x[i] += wi * corr * dx;
                this.y[i] += wi * corr * dy;
                this.z[i] += wi * corr * dz;
                this.x[j] -= w * corr * dx;
                this.y[j] -= w * corr * dy;
                this.z[j] -= w * corr * dz;
            }
        }
        double inv = 1.0 / h;
        for (int i = 1; i < this.count; i++) {
            double cx = this.x[i];
            double cy = this.y[i];
            double cz = this.z[i];
            this.x[i] = this.sx[i];
            this.y[i] = this.sy[i];
            this.z[i] = this.sz[i];
            this.motion.set(cx - this.sx[i], cy - this.sy[i], cz - this.sz[i]);
            double wantedY = this.motion.y;
            this.sweep(i, this.motion);
            if (this.blocked[1] && wantedY < 0.0) {
                this.grounded[i] = true;
            }
            this.x[i] += this.motion.x;
            this.y[i] += this.motion.y;
            this.z[i] += this.motion.z;
            this.vx[i] = (this.x[i] - this.sx[i]) * inv;
            this.vy[i] = (this.y[i] - this.sy[i]) * inv;
            this.vz[i] = (this.z[i] - this.sz[i]) * inv;
            if (this.grounded[i]) {
                double horizontal = Math.hypot(this.vx[i], this.vz[i]);
                if (horizontal > 1.0e-9) {
                    double k = Math.max(0.0, 1.0 - FRICTION * GRAVITY * h / horizontal);
                    this.vx[i] *= k;
                    this.vz[i] *= k;
                }
            }
        }
        double f = this.force.length();
        this.tension += (f - this.tension) * (1.0 - Math.exp(-h / TENSION_SECONDS));
    }

    private void sweep(int i, Vector3d move) {
        this.box[0] = this.x[i] - RADIUS;
        this.box[1] = this.y[i] - RADIUS;
        this.box[2] = this.z[i] - RADIUS;
        this.box[3] = this.x[i] + RADIUS;
        this.box[4] = this.y[i] + RADIUS;
        this.box[5] = this.z[i] + RADIUS;
        this.obstacles[i].sweep(this.box, move, this.blocked);
    }

    public int nodes() {
        return this.count;
    }

    public double x(int i) {
        return this.x[i];
    }

    public double y(int i) {
        return this.y[i];
    }

    public double z(int i) {
        return this.z[i];
    }

    public Vector3d node(int i, float partial, Vector3d out) {
        return out.set(this.lastX[i] + (this.x[i] - this.lastX[i]) * partial, this.lastY[i] + (this.y[i] - this.lastY[i]) * partial,
                this.lastZ[i] + (this.z[i] - this.lastZ[i]) * partial);
    }

    public boolean grounded(int i) {
        return this.grounded[i];
    }

    public Vector3dc force() {
        return this.force;
    }

    public Vector3dc tickForce() {
        return this.tickForce;
    }

    public double tension() {
        return this.tension;
    }

    public boolean taut() {
        return this.taut;
    }

    public double tautSeconds() {
        return this.tautSeconds;
    }

    public double segment() {
        return this.segment;
    }

    public double straightDistance(Vector3dc portWorld) {
        return portWorld.distance(this.anchor);
    }

    public boolean loopUnder(double[] rotorX, double[] rotorZ, int rotors, double radius, double floorY) {
        if (!this.attached) {
            return false;
        }
        double px = this.x[LINKS];
        double pz = this.z[LINKS];
        double peak = 0.0;
        for (int i = LINKS; i > 0; i--) {
            double dx = this.x[i - 1] - this.x[i];
            double dy = this.y[i - 1] - this.y[i];
            double dz = this.z[i - 1] - this.z[i];
            int samples = Math.max(1, (int) Math.ceil(Math.sqrt(dx * dx + dy * dy + dz * dz) / LOOP_STEP));
            for (int s = 1; s <= samples; s++) {
                double t = s / (double) samples;
                double hx = this.x[i] + dx * t;
                double hy = this.y[i] + dy * t;
                double hz = this.z[i] + dz * t;
                double d = Math.hypot(hx - px, hz - pz);
                peak = Math.max(peak, d);
                if (peak - d < radius || hy > floorY + LOOP_HEIGHT || hy < floorY - 1.0) {
                    continue;
                }
                for (int r = 0; r < rotors; r++) {
                    double rx = hx - rotorX[r];
                    double rz = hz - rotorZ[r];
                    if (rx * rx + rz * rz < radius * radius) {
                        return true;
                    }
                }
            }
        }
        return false;
    }
}
