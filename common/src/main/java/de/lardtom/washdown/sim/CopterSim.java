package de.lardtom.washdown.sim;

import de.lardtom.washdown.sim.tether.Carrier;
import org.joml.Quaterniond;
import org.joml.Quaterniondc;
import org.joml.Vector3d;
import org.joml.Vector3dc;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

public final class CopterSim {
    public static final double STEP = 0.001;
    public static final double AUTO_DISARM_SECONDS = 3.0;
    public static final double WALL_RANGE = 1.5;
    public static final double GROUND_RANGE = 3.0;
    public static final double WALL_SUCTION = 0.06;
    public static final double WALL_TORQUE = 2.0;
    public static final double WALL_PUSH = 0.05;
    public static final double GROUND_TORQUE = 1.2;
    public static final double GROUND_PUSH = 0.03;
    public static final double GROUND_LIFT_MAX = 1.25;
    public static final double PHANTOM_DISTANCE = 2.5;
    public static final double RATE_INTEGRAL_SHARE = 1.0;
    public static final double ITERM_RELAX_RATE = 0.1;
    public static final double ITERM_RELAX_SECONDS = 0.1;
    public static final double SKID_FRICTION = 0.6;

    private final CopterSpec spec;
    private final int count;
    private final double[] rx;
    private final double[] ry;
    private final double[] rz;
    private final double[] plane;
    private final int[] spin;
    private final double[] pitchCoef;
    private final double[] rollCoef;
    private final double[] yawCoef;
    private final double[] speed;
    private final double[] thrust;
    private final double[] command;
    private final double[] mix;
    private final double[] integral = new double[3];
    private final double[] integralLimit = new double[3];
    private final double[] relaxTarget = new double[3];
    private final Quaterniond orientation = new Quaterniond();
    private final Vector3d position = new Vector3d();
    private final Vector3d velocity = new Vector3d();
    private final Vector3d omega = new Vector3d();
    private final Vector3d displacement = new Vector3d();
    private final Vector3d scratch = new Vector3d();
    private final Vector3d relative = new Vector3d();
    private final Vector3d airBody = new Vector3d();
    private final Vector3d center = new Vector3d();
    private final Vector3d heading = new Vector3d();
    private final Quaterniond desired = new Quaterniond();
    private final Quaterniond error = new Quaterniond();
    private final Quaterniond step = new Quaterniond();
    private final Random random;
    private final NavController nav;
    private final Gps gps = new Gps();
    private final Airflow airflow = new Airflow();
    private final Wrench wrench = new Wrench();
    private final List<ExternalLoad> loads = new ArrayList<>();
    private final double diskArea;
    private final double inducedDenominator;
    private final double tipRadius;
    private final double kp;
    private final double ki;
    private final double gainX;
    private final double gainY;
    private final double gainZ;
    private double energy;
    private boolean armed;
    private FlightMode mode = FlightMode.POSITION;
    private double mass;
    private double ixx;
    private double iyy;
    private double izz;
    private double power;
    private double powerAverage;
    private double totalThrust;
    private double vortex;
    private double batteryFactor = 1.0;
    private double landedSeconds;
    private boolean infinite;
    private boolean sensorsEnabled = true;
    private Clearance clearance = Clearance.NONE;
    private double phantomSeconds;
    private boolean gpsForcedAttitude;
    private double wallShare;
    private double groundShare;

    public CopterSim(CopterSpec spec) {
        this(spec, 0x5eedL);
    }

    public CopterSim(CopterSpec spec, long seed) {
        this.spec = spec;
        List<RotorSpec> rotors = spec.rotors();
        this.count = rotors.size();
        this.rx = new double[this.count];
        this.ry = new double[this.count];
        this.rz = new double[this.count];
        this.plane = new double[this.count];
        this.spin = new int[this.count];
        this.pitchCoef = new double[this.count];
        this.rollCoef = new double[this.count];
        this.yawCoef = new double[this.count];
        this.speed = new double[this.count];
        this.thrust = new double[this.count];
        this.command = new double[this.count];
        this.mix = new double[this.count];
        double maxX = 1.0e-6;
        double maxZ = 1.0e-6;
        for (int i = 0; i < this.count; i++) {
            RotorSpec rotor = rotors.get(i);
            this.rx[i] = rotor.x();
            this.ry[i] = rotor.y() - spec.comHeight();
            this.rz[i] = rotor.z();
            this.plane[i] = rotor.y();
            this.spin[i] = rotor.spin();
            maxX = Math.max(maxX, Math.abs(rotor.x()));
            maxZ = Math.max(maxZ, Math.abs(rotor.z()));
        }
        double gx = 0.0;
        double gy = 0.0;
        double gz = 0.0;
        double max = spec.rotorMaxThrust();
        for (int i = 0; i < this.count; i++) {
            this.pitchCoef[i] = -this.rz[i] / maxZ;
            this.rollCoef[i] = this.rx[i] / maxX;
            this.yawCoef[i] = -this.spin[i];
            gx += 0.5 * max * this.pitchCoef[i] * -this.rz[i];
            gz += 0.5 * max * this.rollCoef[i] * this.rx[i];
            gy += 0.5 * max * spec.torqueRatio();
        }
        this.gainX = gx;
        this.gainY = gy;
        this.gainZ = gz;
        this.diskArea = spec.diskArea();
        this.inducedDenominator = Math.sqrt(2.0 * CopterSpec.AIR_DENSITY * this.diskArea);
        this.tipRadius = spec.tipRadius();
        this.kp = 0.55 / spec.motorTau();
        this.ki = this.kp * this.kp / 6.0;
        this.energy = spec.batteryJoules();
        this.random = new Random(seed);
        this.nav = new NavController(spec);
        this.updateMass();
    }

    public CopterSpec spec() {
        return this.spec;
    }

    public NavController nav() {
        return this.nav;
    }

    public Gps gps() {
        return this.gps;
    }

    public void addLoad(ExternalLoad load) {
        if (!this.loads.contains(load)) {
            this.loads.add(load);
        }
    }

    public void removeLoad(ExternalLoad load) {
        this.loads.remove(load);
    }

    public void clearLoads() {
        this.loads.clear();
    }

    public List<ExternalLoad> loads() {
        return List.copyOf(this.loads);
    }

    public Carrier carrierAt(FramePoint point) {
        return new PointCarrier(point);
    }

    public void resetLevel(double yawDegrees) {
        this.orientation.identity().rotateY(Math.PI - Math.toRadians(yawDegrees));
        this.velocity.zero();
        this.omega.zero();
        Arrays.fill(this.integral, 0.0);
        this.nav.reset();
    }

    public void setOrientation(Quaterniondc q) {
        this.orientation.set(q).normalize();
    }

    public void setVelocity(Vector3d v) {
        this.velocity.set(v);
    }

    public void setPosition(double x, double y, double z) {
        this.position.set(x, y, z);
    }

    public void setOmega(Vector3d w) {
        this.omega.set(w);
    }

    public boolean arm(boolean throttleSafe) {
        if (!throttleSafe || this.energy <= 0.0) {
            return false;
        }
        this.armed = true;
        this.landedSeconds = 0.0;
        Arrays.fill(this.integral, 0.0);
        this.nav.reset();
        return true;
    }

    public void forceArmed(boolean value) {
        this.armed = value && this.energy > 0.0;
    }

    public void disarm() {
        this.armed = false;
    }

    public boolean toggleMode() {
        return this.setMode(this.mode.next());
    }

    public boolean setMode(FlightMode value) {
        if (value == FlightMode.POSITION && this.gps.lost()) {
            return false;
        }
        if (value != this.mode) {
            this.nav.resetHorizontal();
        }
        if (value == FlightMode.POSITION) {
            this.gpsForcedAttitude = false;
        }
        this.mode = value;
        return true;
    }

    public void forceMode(FlightMode value) {
        if (value != this.mode) {
            this.nav.resetHorizontal();
        }
        this.mode = value;
    }

    public boolean positionAvailable() {
        return !this.gps.lost();
    }

    public void setEnergyFraction(double fraction) {
        this.energy = Math.max(0.0, Math.min(1.0, fraction)) * this.spec.batteryJoules();
    }

    public void setSensorsEnabled(boolean value) {
        this.sensorsEnabled = value;
        if (!value) {
            this.phantomSeconds = 0.0;
            this.clearance = Clearance.NONE;
        }
    }

    public boolean sensorsEnabled() {
        return this.sensorsEnabled;
    }

    public boolean sensorFalseAlarm(double seconds) {
        if (!this.sensorsEnabled || !(seconds > 0.0)) {
            return false;
        }
        this.phantomSeconds = Math.max(this.phantomSeconds, seconds);
        return true;
    }

    public boolean falseAlarmActive() {
        return this.phantomSeconds > 0.0;
    }

    public Clearance clearance() {
        return this.clearance;
    }

    public boolean obstacleBraking() {
        return this.armed && this.mode == FlightMode.POSITION && this.nav.obstacleBraking();
    }

    public boolean tiltLimited() {
        return this.armed && this.mode == FlightMode.POSITION && this.nav.tiltLimited();
    }

    public boolean gpsForcedAttitude() {
        return this.gpsForcedAttitude;
    }

    public void tick(Controls in, Environment env, double dt) {
        this.displacement.zero();
        this.infinite = env.infiniteBattery();
        this.gps.update(env.skyView(), dt, this.random);
        if (this.gps.lost() && this.mode == FlightMode.POSITION) {
            this.forceMode(FlightMode.ATTITUDE);
            this.gpsForcedAttitude = true;
        }
        this.airflow.update(env, dt, this.random);
        this.phantomSeconds = Math.max(0.0, this.phantomSeconds - dt);
        Clearance seen = this.sensorsEnabled ? env.clearance() : Clearance.NONE;
        if (this.sensorsEnabled && this.phantomSeconds > 0.0) {
            seen = seen.with(ObstacleSide.FRONT, Math.min(seen.front(), env.brakeDistance() * PHANTOM_DISTANCE / Environment.BRAKE_DEFAULT));
        }
        this.clearance = seen;
        this.wallShare = env.wallDistance() < WALL_RANGE ? clamp(1.0 - env.wallDistance() / WALL_RANGE, 0.0, 1.0) : 0.0;
        double ground = env.groundDistance() < GROUND_RANGE ? clamp(1.0 - env.groundDistance() / GROUND_RANGE, 0.0, 1.0) : 0.0;
        this.groundShare = env.onGround() ? 0.0 : ground * ground;
        int steps = Math.max(1, (int) Math.round(dt / STEP));
        double h = dt / steps;
        for (int s = 0; s < steps; s++) {
            this.substep(in, env, h);
        }
        this.powerAverage += (this.power - this.powerAverage) * (1.0 - Math.exp(-dt / 5.0));
        if (this.armed && this.nav.landedIdle() && env.onGround() && this.velocity.length() < 0.5) {
            this.landedSeconds += dt;
            if (this.landedSeconds >= AUTO_DISARM_SECONDS) {
                this.armed = false;
            }
        } else {
            this.landedSeconds = 0.0;
        }
    }

    public double resolveCollision(Vector3d actual, double dt) {
        double before = this.velocity.length();
        double dx = actual.x - this.displacement.x;
        double dy = actual.y - this.displacement.y;
        double dz = actual.z - this.displacement.z;
        double impact = 0.0;
        if (Math.abs(dx) > 1.0e-4) {
            impact += sq(this.velocity.x - actual.x / dt);
            this.velocity.x = actual.x / dt;
        }
        if (Math.abs(dy) > 1.0e-4) {
            impact += sq(this.velocity.y - actual.y / dt);
            this.velocity.y = actual.y / dt;
        }
        if (Math.abs(dz) > 1.0e-4) {
            impact += sq(this.velocity.z - actual.z / dt);
            this.velocity.z = actual.z / dt;
        }
        if (impact > 0.0 && before > 0.0) {
            this.omega.mul(0.6);
        }
        return Math.sqrt(impact);
    }

    private void substep(Controls in, Environment env, double h) {
        Controls cmd = this.armed ? this.nav.update(in, this, env, h) : in;
        double throttle = cmd.throttle();
        double idle = this.spec.idleCommand();
        boolean grounded = env.onGround() && throttle < 0.12;
        double tx = 0.0;
        double ty = 0.0;
        double tz = 0.0;
        if (this.armed) {
            this.targetRates(cmd, this.scratch);
            double[] target = {this.scratch.x, this.scratch.y, this.scratch.z};
            double limitRad = Math.toRadians(this.tiltLimitDegrees());
            double[] command = {cmd.pitch() * limitRad, this.scratch.y, cmd.roll() * limitRad};
            double[] rate = {this.omega.x, this.omega.y, this.omega.z};
            double[] inertia = {this.ixx, this.iyy, this.izz};
            double[] gain = {this.gainX, this.gainY, this.gainZ};
            double[] out = new double[3];
            for (int a = 0; a < 3; a++) {
                double err = target[a] - rate[a];
                if (grounded) {
                    this.integral[a] = 0.0;
                    this.relaxTarget[a] = command[a];
                } else {
                    this.relaxTarget[a] += (command[a] - this.relaxTarget[a]) * (1.0 - Math.exp(-h / ITERM_RELAX_SECONDS));
                    double relax = clamp(1.0 - Math.abs(command[a] - this.relaxTarget[a]) / ITERM_RELAX_RATE, 0.0, 1.0);
                    this.integral[a] = clamp(this.integral[a] + err * h * relax, -this.integralLimit[a], this.integralLimit[a]);
                }
                double accel = this.kp * err + this.ki * this.integral[a];
                out[a] = clamp(inertia[a] * accel / gain[a], -1.0, 1.0);
            }
            tx = out[0];
            ty = out[1];
            tz = out[2];
        }
        this.mix(tx, ty, tz, idle + (1.0 - idle) * throttle, idle);
        double lag = 1.0 - Math.exp(-h / this.spec.motorTau());
        for (int i = 0; i < this.count; i++) {
            double target = this.armed ? Math.sqrt(this.command[i]) : 0.0;
            this.speed[i] += (target - this.speed[i]) * lag;
        }
        this.relative.set(this.velocity).sub(this.airflow.wind());
        this.orientation.transformInverse(this.relative, this.airBody);
        double axial = this.airBody.y;
        double inflow = clamp(1.0 - Math.max(0.0, axial) / this.spec.pitchSpeed(), 0.0, 1.0);
        double hoverPerDisk = this.mass * CopterSpec.GRAVITY / Math.max(1, this.count);
        double vh = Math.sqrt(hoverPerDisk / (2.0 * CopterSpec.AIR_DENSITY * this.diskArea));
        double sink = -axial / vh;
        double horizontal = Math.sqrt(this.airBody.x * this.airBody.x + this.airBody.z * this.airBody.z);
        this.vortex = sink > 0.4 && sink < 1.8 && horizontal < vh ? 0.3 * Math.sin(Math.PI * (sink - 0.4) / 1.4) * (1.0 - horizontal / vh) : 0.0;
        double soc = this.energy / this.spec.batteryJoules();
        this.batteryFactor = this.infinite ? 1.0 : soc <= 0.0 ? 0.0 : 0.8 + 0.2 * Math.sqrt(soc);
        double translational = Math.max(0.35, 1.0 / Math.sqrt(1.0 + sq(horizontal / Math.max(0.5, vh))));
        double max = this.spec.rotorMaxThrust();
        double t = 0.0;
        double mx = 0.0;
        double my = 0.0;
        double mz = 0.0;
        double profile = 0.0;
        double induced = 0.0;
        for (int i = 0; i < this.count; i++) {
            double ground = this.groundLift(env.groundDistance() + this.plane[i]);
            double f = max * this.speed[i] * this.speed[i] * inflow * ground * this.batteryFactor * (1.0 - this.vortex);
            this.thrust[i] = f;
            t += f;
            mx += -this.rz[i] * f;
            mz += this.rx[i] * f;
            my += -this.spin[i] * this.spec.torqueRatio() * f;
            profile += 0.02 * max * this.speed[i];
            induced += Math.pow(f, 1.5) / (this.spec.figureOfMerit() * this.inducedDenominator) * translational;
        }
        double p = (induced + t * Math.max(0.0, axial) + profile) / this.spec.driveEfficiency();
        this.totalThrust = t;
        this.power = p;
        if (!this.infinite) {
            this.energy = Math.max(0.0, this.energy - p * h);
        }
        double weight = this.mass * CopterSpec.GRAVITY;
        double load = clamp(t / weight, 0.0, 1.5);
        if (this.vortex > 0.0) {
            double shake = this.vortex * this.mass * 0.6;
            mx += (this.random.nextDouble() - 0.5) * shake;
            mz += (this.random.nextDouble() - 0.5) * shake;
        }
        double unrest = (WALL_TORQUE * this.wallShare + GROUND_TORQUE * this.groundShare) * load;
        mx += unrest * this.airflow.torque(0);
        my += 0.5 * unrest * this.airflow.torque(1);
        mz += unrest * this.airflow.torque(2);
        double q = 0.5 * CopterSpec.AIR_DENSITY;
        double drag = this.spec.rotorDrag() * t;
        double fx = -q * this.spec.cdaSide() * Math.abs(this.airBody.x) * this.airBody.x - drag * this.airBody.x;
        double fy = t - q * this.spec.cdaTop() * Math.abs(this.airBody.y) * this.airBody.y;
        double fz = -q * this.spec.cdaFront() * Math.abs(this.airBody.z) * this.airBody.z - drag * this.airBody.z;
        this.scratch.set(fx, fy, fz);
        this.orientation.transform(this.scratch);
        this.scratch.y -= weight;
        if (this.wallShare > 0.0) {
            double suction = WALL_SUCTION * weight * this.wallShare * this.wallShare * load;
            this.scratch.x += suction * env.wallX();
            this.scratch.z += suction * env.wallZ();
        }
        double push = (WALL_PUSH * this.wallShare + GROUND_PUSH * this.groundShare) * weight * load;
        this.scratch.add(push * this.airflow.push(0), 0.5 * push * this.airflow.push(1), push * this.airflow.push(2));
        if (!this.loads.isEmpty()) {
            this.center.set(this.position.x, this.position.y + this.spec.comHeight(), this.position.z);
            this.wrench.begin(this.orientation, this.center);
            for (int i = 0; i < this.loads.size(); i++) {
                this.loads.get(i).apply(this, h, this.wrench);
            }
            this.scratch.add(this.wrench.force());
            Vector3dc torque = this.wrench.torque();
            mx += torque.x();
            my += torque.y();
            mz += torque.z();
        }
        this.velocity.fma(h / this.mass, this.scratch);
        mx -= this.ixx * 0.3 * this.omega.x;
        my -= this.iyy * 0.3 * this.omega.y;
        mz -= this.izz * 0.3 * this.omega.z;
        double lx = this.ixx * this.omega.x;
        double ly = this.iyy * this.omega.y;
        double lz = this.izz * this.omega.z;
        double cx = this.omega.y * lz - this.omega.z * ly;
        double cy = this.omega.z * lx - this.omega.x * lz;
        double cz = this.omega.x * ly - this.omega.y * lx;
        this.omega.x += (mx - cx) / this.ixx * h;
        this.omega.y += (my - cy) / this.iyy * h;
        this.omega.z += (mz - cz) / this.izz * h;
        if (env.onGround() && t < 0.9 * weight) {
            this.settle(h, (weight - t) / this.mass);
        }
        this.orientation.mul(this.step.identity().integrate(h, this.omega.x, this.omega.y, this.omega.z)).normalize();
        this.displacement.fma(h, this.velocity);
        this.position.fma(h, this.velocity);
    }

    private double groundLift(double height) {
        if (height <= this.tipRadius * 0.3) {
            return GROUND_LIFT_MAX;
        }
        double k = this.tipRadius / (4.0 * height);
        return clamp(1.0 / (1.0 - k * k), 1.0, GROUND_LIFT_MAX);
    }

    private void settle(double h, double normal) {
        double k = Math.exp(-h * 8.0);
        this.omega.x *= k;
        this.omega.z *= k;
        this.omega.y *= Math.exp(-h * 4.0);
        this.levelHeading(this.desired);
        this.orientation.slerp(this.desired, 1.0 - Math.exp(-h * 6.0));
        double friction = Math.exp(-h * 3.0);
        this.velocity.x *= friction;
        this.velocity.z *= friction;
        double horizontal = Math.hypot(this.velocity.x, this.velocity.z);
        if (horizontal > 1.0e-9) {
            double skid = Math.max(0.0, 1.0 - SKID_FRICTION * Math.max(0.0, normal) * h / horizontal);
            this.velocity.x *= skid;
            this.velocity.z *= skid;
        }
    }

    private void levelHeading(Quaterniond out) {
        Vector3d f = this.forwardHorizontal(this.heading);
        out.identity().rotateY(Math.atan2(-f.x, -f.z));
    }

    public Vector3d forwardHorizontal(Vector3d out) {
        this.orientation.transform(out.set(0.0, 0.0, -1.0));
        double fx = out.x;
        double fz = out.z;
        if (fx * fx + fz * fz < 1.0e-4) {
            double sign = out.y < 0.0 ? 1.0 : -1.0;
            this.orientation.transform(out.set(0.0, 1.0, 0.0));
            fx = out.x * sign;
            fz = out.z * sign;
        }
        double length = Math.max(1.0e-9, Math.hypot(fx, fz));
        return out.set(fx / length, 0.0, fz / length);
    }

    public double tiltLimitDegrees() {
        return this.mode == FlightMode.POSITION ? this.spec.angleLimitDeg() : this.spec.manualAngleDeg();
    }

    private void targetRates(Controls in, Vector3d out) {
        double yaw = -this.spec.yawRates().radiansPerSecond(in.yaw());
        double limit = Math.toRadians(this.tiltLimitDegrees());
        this.levelHeading(this.desired);
        this.desired.rotateX(-in.pitch() * limit).rotateZ(-in.roll() * limit);
        this.orientation.conjugate(this.error).mul(this.desired);
        if (this.error.w < 0.0) {
            this.error.set(-this.error.x, -this.error.y, -this.error.z, -this.error.w);
        }
        double s = Math.sqrt(this.error.x * this.error.x + this.error.y * this.error.y + this.error.z * this.error.z);
        double angle = 2.0 * Math.atan2(s, this.error.w);
        double scale = s > 1.0e-9 ? angle / s : 2.0;
        double gain = this.spec.angleGain() * this.kp;
        double maxRate = Math.toRadians(this.spec.rollPitchRates().maxDegPerSecond());
        out.set(clamp(gain * this.error.x * scale, -maxRate, maxRate), yaw, clamp(gain * this.error.z * scale, -maxRate, maxRate));
    }

    private void mix(double tx, double ty, double tz, double throttle, double floor) {
        if (!this.armed) {
            Arrays.fill(this.command, 0.0);
            return;
        }
        double lo = Double.MAX_VALUE;
        double hi = -Double.MAX_VALUE;
        for (int i = 0; i < this.count; i++) {
            double m = 0.5 * (tx * this.pitchCoef[i] + tz * this.rollCoef[i]);
            this.mix[i] = m;
            lo = Math.min(lo, m);
            hi = Math.max(hi, m);
        }
        double range = hi - lo;
        double room = 1.0 - floor;
        if (range > room) {
            double k = room / range;
            for (int i = 0; i < this.count; i++) {
                this.mix[i] *= k;
            }
            lo *= k;
            hi *= k;
        }
        double base = clamp(throttle, floor - lo, 1.0 - hi);
        double yawScale = 1.0;
        for (int i = 0; i < this.count; i++) {
            double y = 0.5 * ty * this.yawCoef[i];
            if (y > 1.0e-12) {
                yawScale = Math.min(yawScale, (1.0 - base - this.mix[i]) / y);
            } else if (y < -1.0e-12) {
                yawScale = Math.min(yawScale, (floor - base - this.mix[i]) / y);
            }
        }
        yawScale = clamp(yawScale, 0.0, 1.0);
        for (int i = 0; i < this.count; i++) {
            this.command[i] = clamp(base + this.mix[i] + yawScale * 0.5 * ty * this.yawCoef[i], floor, 1.0);
        }
    }

    public double[] mixFor(double tx, double ty, double tz, double throttle) {
        boolean was = this.armed;
        this.armed = true;
        this.mix(tx, ty, tz, throttle, this.spec.idleCommand());
        this.armed = was;
        return this.command.clone();
    }

    private void updateMass() {
        double lance = this.spec.lanceMass();
        double central = this.spec.centralMass() + this.spec.payloadMass() - lance;
        double w = this.spec.bodyWidth();
        double hgt = this.spec.bodyHeight();
        double l = this.spec.bodyLength();
        double xx = central / 12.0 * (hgt * hgt + l * l);
        double yy = central / 12.0 * (w * w + l * l);
        double zz = central / 12.0 * (w * w + hgt * hgt);
        double unit = this.spec.rotorUnitMass();
        double armMass = unit * this.spec.armShare();
        double motor = unit - armMass;
        for (int i = 0; i < this.count; i++) {
            double x2 = this.rx[i] * this.rx[i];
            double y2 = this.ry[i] * this.ry[i];
            double z2 = this.rz[i] * this.rz[i];
            xx += (motor + armMass / 3.0) * (y2 + z2);
            yy += (motor + armMass / 3.0) * (x2 + z2);
            zz += (motor + armMass / 3.0) * (x2 + y2);
        }
        FramePoint tip = this.spec.nozzle();
        FramePoint root = this.spec.lancePivot();
        double yc = 0.5 * (root.y() + tip.y());
        double zc = 0.5 * (root.z() + tip.z());
        double length = Math.hypot(tip.y() - root.y(), tip.z() - root.z());
        double rod = lance * length * length / 12.0;
        xx += lance * (yc * yc + zc * zc) + rod;
        yy += lance * zc * zc + rod;
        zz += lance * yc * yc;
        this.mass = central + lance + unit * this.count;
        this.ixx = xx;
        this.iyy = yy;
        this.izz = zz;
        double[] inertia = {xx, yy, zz};
        double[] gain = {this.gainX, this.gainY, this.gainZ};
        for (int a = 0; a < 3; a++) {
            double alphaMax = gain[a] / inertia[a];
            this.integralLimit[a] = RATE_INTEGRAL_SHARE * alphaMax / this.ki;
        }
    }

    public Vector3d pointWorld(FramePoint point, Vector3d out) {
        this.orientation.transform(point.toVector(out));
        return out.add(this.position.x, this.position.y + this.spec.comHeight(), this.position.z);
    }

    public Vector3d pointVelocity(FramePoint point, Vector3d out) {
        double bx = this.omega.y * point.z() - this.omega.z * point.y();
        double by = this.omega.z * point.x() - this.omega.x * point.z();
        double bz = this.omega.x * point.y() - this.omega.y * point.x();
        this.orientation.transform(out.set(bx, by, bz));
        return out.add(this.velocity);
    }

    public double inverseMassAt(FramePoint point, Vector3dc worldDirection) {
        Vector3d n = this.orientation.transformInverse(new Vector3d(worldDirection));
        double cx = point.y() * n.z - point.z() * n.y;
        double cy = point.z() * n.x - point.x() * n.z;
        double cz = point.x() * n.y - point.y() * n.x;
        return 1.0 / this.mass + cx * cx / this.ixx + cy * cy / this.iyy + cz * cz / this.izz;
    }

    public void applyImpulse(FramePoint point, Vector3dc worldImpulse) {
        this.velocity.fma(1.0 / this.mass, worldImpulse);
        Vector3d n = this.orientation.transformInverse(new Vector3d(worldImpulse));
        this.omega.x += (point.y() * n.z - point.z() * n.y) / this.ixx;
        this.omega.y += (point.z() * n.x - point.x() * n.z) / this.iyy;
        this.omega.z += (point.x() * n.y - point.y() * n.x) / this.izz;
    }

    public double estimateX() {
        return this.position.x + this.gps.errorX();
    }

    public double estimateZ() {
        return this.position.z + this.gps.errorZ();
    }

    public Vector3dc wind() {
        return this.airflow.wind();
    }

    public double wallShare() {
        return this.wallShare;
    }

    public double groundShare() {
        return this.groundShare;
    }

    public double availableThrust() {
        return this.spec.totalMaxThrust() * this.batteryFactor;
    }

    public double totalMass() {
        return this.mass;
    }

    public Quaterniond orientation() {
        return this.orientation;
    }

    public Vector3d position() {
        return this.position;
    }

    public Vector3d velocity() {
        return this.velocity;
    }

    public Vector3d omega() {
        return this.omega;
    }

    public Vector3d displacement() {
        return this.displacement;
    }

    public int rotorCount() {
        return this.count;
    }

    public double rotorSpeed(int i) {
        return this.speed[i];
    }

    public double rotorThrust(int i) {
        return this.thrust[i];
    }

    public void setRotorSpeed(int i, double value) {
        this.speed[i] = clamp(value, 0.0, 1.0);
    }

    public double thrust() {
        return this.totalThrust;
    }

    public double power() {
        return this.power;
    }

    public double powerAverage() {
        return this.powerAverage;
    }

    public double mass() {
        return this.mass;
    }

    public double inertiaX() {
        return this.ixx;
    }

    public double inertiaY() {
        return this.iyy;
    }

    public double inertiaZ() {
        return this.izz;
    }

    public double energyFraction() {
        return this.energy / this.spec.batteryJoules();
    }

    public double energyJoules() {
        return this.energy;
    }

    public boolean armed() {
        return this.armed;
    }

    public FlightMode mode() {
        return this.mode;
    }

    public double vortex() {
        return this.vortex;
    }

    public double throttleOutput() {
        return this.nav.lastThrottle();
    }

    private static double sq(double v) {
        return v * v;
    }

    private static double clamp(double v, double lo, double hi) {
        return v < lo ? lo : Math.min(v, hi);
    }

    private final class PointCarrier implements Carrier {
        private final FramePoint point;
        private final Vector3d impulse = new Vector3d();

        private PointCarrier(FramePoint point) {
            this.point = point;
        }

        @Override
        public Vector3d hangPoint(Vector3d out) {
            return CopterSim.this.pointWorld(this.point, out);
        }

        @Override
        public Vector3d hangVelocity(Vector3d out) {
            return CopterSim.this.pointVelocity(this.point, out);
        }

        @Override
        public Quaterniondc orientation() {
            return CopterSim.this.orientation;
        }

        @Override
        public double mass() {
            return CopterSim.this.mass;
        }

        @Override
        public double inverseMassAt(Vector3d direction) {
            return CopterSim.this.inverseMassAt(this.point, direction);
        }

        @Override
        public void applyForceAtHang(Vector3d force, double dt) {
            CopterSim.this.applyImpulse(this.point, this.impulse.set(force).mul(dt));
        }
    }
}
