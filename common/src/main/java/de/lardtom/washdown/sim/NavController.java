package de.lardtom.washdown.sim;

import org.joml.Quaterniond;
import org.joml.Vector3d;

public final class NavController {
    public static final double STICK_DEADBAND = 0.05;
    public static final double THROTTLE_HIGH = 0.58;
    public static final double THROTTLE_LOW = 0.42;
    public static final double HOLD_CAPTURE_SPEED = 0.4;
    public static final double ALTITUDE_CAPTURE_SPEED = 0.3;
    public static final double TILT_LIMIT_ON = 0.4;
    public static final double TILT_LIMIT_OFF = 0.8;
    public static final double TILT_SLEW_DPS = 90.0;
    public static final double TILT_STALL_SHARE = 0.3;
    public static final double ACCEL_FILTER_SECONDS = 0.3;

    private final CopterSpec spec;
    private final NavLimits limits;
    private final Vector3d up = new Vector3d();
    private final Vector3d forward = new Vector3d();
    private boolean holding;
    private double holdX;
    private double holdZ;
    private boolean altitudeHolding;
    private double altitudeTarget;
    private double integralX;
    private double integralZ;
    private double integralY;
    private double climbCommand;
    private double lastThrottle;
    private boolean landedIdle;
    private boolean braking;
    private ObstacleSide brakeSide;
    private double limitSeconds;
    private boolean tiltLimited;
    private double pitchOut;
    private double rollOut;
    private double lastVx = Double.NaN;
    private double lastVz;
    private double accelX;
    private double accelZ;

    public NavController(CopterSpec spec) {
        this.spec = spec;
        this.limits = spec.nav();
    }

    public void reset() {
        this.resetHorizontal();
        this.altitudeHolding = false;
        this.integralY = 0.0;
    }

    public void resetHorizontal() {
        this.holding = false;
        this.integralX = 0.0;
        this.integralZ = 0.0;
        this.braking = false;
        this.brakeSide = null;
        this.limitSeconds = 0.0;
        this.tiltLimited = false;
        this.pitchOut = 0.0;
        this.rollOut = 0.0;
        this.lastVx = Double.NaN;
        this.accelX = 0.0;
        this.accelZ = 0.0;
    }

    public void holdAt(double x, double z) {
        this.holding = true;
        this.holdX = x;
        this.holdZ = z;
    }

    public boolean holding() {
        return this.holding;
    }

    public double holdX() {
        return this.holdX;
    }

    public double holdZ() {
        return this.holdZ;
    }

    public boolean altitudeHolding() {
        return this.altitudeHolding;
    }

    public double altitudeTarget() {
        return this.altitudeTarget;
    }

    public double climbCommand() {
        return this.climbCommand;
    }

    public double lastThrottle() {
        return this.lastThrottle;
    }

    public boolean landedIdle() {
        return this.landedIdle;
    }

    public boolean obstacleBraking() {
        return this.braking;
    }

    public ObstacleSide brakeSide() {
        return this.brakeSide;
    }

    public boolean tiltLimited() {
        return this.tiltLimited;
    }

    public double integralX() {
        return this.integralX;
    }

    public double integralZ() {
        return this.integralZ;
    }

    public NavLimits limits() {
        return this.limits;
    }

    public double climbFor(double throttle, double groundDistance) {
        if (throttle > THROTTLE_HIGH) {
            return (throttle - THROTTLE_HIGH) / (1.0 - THROTTLE_HIGH) * this.limits.maxClimb();
        }
        if (throttle < THROTTLE_LOW) {
            double sink = this.limits.maxSink();
            if (groundDistance < this.limits.slowZone()) {
                double k = Math.max(0.0, groundDistance) / this.limits.slowZone();
                sink = this.limits.landingSink() + (sink - this.limits.landingSink()) * k;
            }
            return -(THROTTLE_LOW - throttle) / THROTTLE_LOW * sink;
        }
        return 0.0;
    }

    public double stickSpeed(double stick) {
        double e = this.limits.stickExpo();
        return (e * stick * stick * stick + (1.0 - e) * stick) * this.limits.maxSpeed();
    }

    public double brakeAllowance(double distance, double brakeDistance) {
        if (!Double.isFinite(distance)) {
            return this.limits.maxSpeed();
        }
        double room = Math.max(0.0, distance - brakeDistance - this.limits.brakeMargin());
        double linear = this.limits.brakeGain() * room;
        double stopping = Math.sqrt(2.0 * this.limits.brakeDecel() * room);
        return clamp(Math.min(linear, stopping), 0.0, this.limits.maxSpeed());
    }

    public Controls update(Controls in, CopterSim sim, Environment env, double h) {
        Quaterniond q = sim.orientation();
        Vector3d v = sim.velocity();
        Vector3d p = sim.position();
        this.climbCommand = this.climbFor(in.throttle(), env.groundDistance());
        if (env.onGround() && this.climbCommand <= 0.0) {
            this.reset();
            this.landedIdle = true;
            this.lastThrottle = 0.0;
            return new Controls(0.0, 0.0, 0.0, 0.0);
        }
        this.landedIdle = false;
        double g = CopterSpec.GRAVITY;
        double vzCommand;
        if (this.climbCommand == 0.0) {
            if (!this.altitudeHolding) {
                if (Math.abs(v.y) < ALTITUDE_CAPTURE_SPEED) {
                    this.altitudeHolding = true;
                    this.altitudeTarget = p.y;
                }
                vzCommand = 0.0;
            } else {
                vzCommand = clamp(this.limits.altitudeGain() * (this.altitudeTarget - p.y), -this.limits.maxSink(), this.limits.maxClimb());
            }
        } else {
            this.altitudeHolding = false;
            vzCommand = this.climbCommand;
        }
        double vzError = vzCommand - v.y;
        double climbLimit = this.limits.climbIntegralLimit();
        this.integralY = clamp(this.integralY + this.limits.climbIntegral() * vzError * h, -climbLimit, climbLimit);
        double az = clamp(this.limits.climbGain() * vzError + this.integralY, -4.0, 6.0);
        sim.forwardHorizontal(this.forward);
        double fx = this.forward.x;
        double fz = this.forward.z;
        double rx = -fz;
        double rz = fx;
        double rollStick;
        double pitchStick;
        if (sim.mode() == FlightMode.POSITION) {
            double limitRad = Math.toRadians(sim.tiltLimitDegrees());
            double maxSpeed = this.limits.maxSpeed();
            double ex = sim.estimateX();
            double ez = sim.estimateZ();
            boolean centered = Math.abs(in.pitch()) < STICK_DEADBAND && Math.abs(in.roll()) < STICK_DEADBAND;
            double cx;
            double cz;
            if (centered) {
                if (!this.holding) {
                    if (Math.hypot(v.x, v.z) < HOLD_CAPTURE_SPEED) {
                        this.holdAt(ex, ez);
                    }
                    cx = 0.0;
                    cz = 0.0;
                } else {
                    cx = this.limits.positionGain() * (this.holdX - ex);
                    cz = this.limits.positionGain() * (this.holdZ - ez);
                    double cl = Math.hypot(cx, cz);
                    if (cl > maxSpeed) {
                        cx *= maxSpeed / cl;
                        cz *= maxSpeed / cl;
                    }
                }
            } else {
                this.holding = false;
                double vf = this.stickSpeed(in.pitch());
                double vr = this.stickSpeed(in.roll());
                double vl = Math.hypot(vf, vr);
                if (vl > maxSpeed) {
                    vf *= maxSpeed / vl;
                    vr *= maxSpeed / vl;
                }
                cx = fx * vf + rx * vr;
                cz = fz * vf + rz * vr;
            }
            Clearance clear = sim.clearance();
            double along = cx * fx + cz * fz;
            double side = cx * rx + cz * rz;
            this.braking = false;
            this.brakeSide = null;
            double allowedFront = this.brakeAllowance(clear.front(), env.brakeDistance());
            double allowedBack = this.brakeAllowance(clear.back(), env.brakeDistance());
            double allowedRight = this.brakeAllowance(clear.right(), env.brakeDistance());
            double allowedLeft = this.brakeAllowance(clear.left(), env.brakeDistance());
            double limitedAlong = along;
            double limitedSide = side;
            if (along > allowedFront + 1.0e-6) {
                limitedAlong = allowedFront;
                this.brake(ObstacleSide.FRONT);
            } else if (along < -allowedBack - 1.0e-6) {
                limitedAlong = -allowedBack;
                this.brake(ObstacleSide.BACK);
            }
            if (side > allowedRight + 1.0e-6) {
                limitedSide = allowedRight;
                this.brake(ObstacleSide.RIGHT);
            } else if (side < -allowedLeft - 1.0e-6) {
                limitedSide = -allowedLeft;
                this.brake(ObstacleSide.LEFT);
            }
            if (this.braking) {
                cx += (limitedAlong - along) * fx + (limitedSide - side) * rx;
                cz += (limitedAlong - along) * fz + (limitedSide - side) * rz;
            }
            double exv = cx - v.x;
            double ezv = cz - v.z;
            double maxAccel = g * Math.tan(limitRad);
            double limit = Math.min(this.limits.integralLimit(), maxAccel);
            double nextX = this.integralX + this.limits.velocityIntegral() * exv * h;
            double nextZ = this.integralZ + this.limits.velocityIntegral() * ezv * h;
            double il = Math.hypot(nextX, nextZ);
            if (il > limit) {
                nextX *= limit / il;
                nextZ *= limit / il;
            }
            double ax = this.limits.velocityGain() * exv + nextX;
            double azH = this.limits.velocityGain() * ezv + nextZ;
            double al = Math.hypot(ax, azH);
            boolean clipped = al > maxAccel;
            if (!clipped || Math.hypot(nextX, nextZ) < Math.hypot(this.integralX, this.integralZ)) {
                this.integralX = nextX;
                this.integralZ = nextZ;
            } else {
                ax = this.limits.velocityGain() * exv + this.integralX;
                azH = this.limits.velocityGain() * ezv + this.integralZ;
                al = Math.hypot(ax, azH);
            }
            if (al > maxAccel) {
                ax *= maxAccel / al;
                azH *= maxAccel / al;
            }
            if (Double.isFinite(this.lastVx)) {
                double k = 1.0 - Math.exp(-h / ACCEL_FILTER_SECONDS);
                this.accelX += ((v.x - this.lastVx) / h - this.accelX) * k;
                this.accelZ += ((v.z - this.lastVz) / h - this.accelZ) * k;
            }
            this.lastVx = v.x;
            this.lastVz = v.z;
            double demand = Math.hypot(ax, azH);
            double achieved = demand > 1.0e-9 ? (this.accelX * ax + this.accelZ * azH) / demand : 0.0;
            q.transform(this.up.set(0.0, 1.0, 0.0));
            boolean leaning = Math.acos(clamp(this.up.y, -1.0, 1.0)) >= 0.9 * limitRad;
            boolean stalled = clipped && leaning && achieved < TILT_STALL_SHARE * maxAccel;
            this.limitSeconds = stalled ? Math.min(TILT_LIMIT_OFF, this.limitSeconds + h) : Math.max(0.0, this.limitSeconds - h);
            if (this.limitSeconds >= TILT_LIMIT_ON) {
                this.tiltLimited = true;
            } else if (this.limitSeconds <= 0.0) {
                this.tiltLimited = false;
            }
            double aForward = ax * fx + azH * fz;
            double aRight = ax * rx + azH * rz;
            double slew = TILT_SLEW_DPS / Math.toDegrees(limitRad) * h;
            this.pitchOut += clamp(clamp(Math.atan2(aForward, g) / limitRad, -1.0, 1.0) - this.pitchOut, -slew, slew);
            this.rollOut += clamp(clamp(Math.atan2(aRight, g) / limitRad, -1.0, 1.0) - this.rollOut, -slew, slew);
            pitchStick = this.pitchOut;
            rollStick = this.rollOut;
        } else {
            this.resetHorizontal();
            pitchStick = in.pitch();
            rollStick = in.roll();
        }
        double lift = sim.mass() * (g + az);
        q.transform(this.up.set(0.0, 1.0, 0.0));
        double thrust = Math.max(0.0, lift) / Math.max(0.5, this.up.y);
        double available = sim.availableThrust();
        double base = available > 0.0 ? thrust / available : 1.0;
        double idle = this.spec.idleCommand();
        double throttle = clamp((base - idle) / (1.0 - idle), 0.0, 1.0);
        this.lastThrottle = throttle;
        return new Controls(rollStick, pitchStick, in.yaw(), throttle);
    }

    private void brake(ObstacleSide side) {
        this.braking = true;
        if (this.brakeSide == null) {
            this.brakeSide = side;
        }
    }

    private static double clamp(double v, double lo, double hi) {
        return v < lo ? lo : Math.min(v, hi);
    }
}
