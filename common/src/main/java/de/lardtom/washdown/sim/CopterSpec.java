package de.lardtom.washdown.sim;

import java.util.ArrayList;
import java.util.List;

public record CopterSpec(
        String id,
        String label,
        List<RotorSpec> rotors,
        double comHeight,
        double centralMass,
        double payloadMass,
        double rotorUnitMass,
        double armShare,
        double lanceMass,
        double bodyWidth,
        double bodyHeight,
        double bodyLength,
        double rotorDiameter,
        double rotorMaxThrust,
        double torqueRatio,
        double motorTau,
        double idle,
        double pitchSpeed,
        double cdaFront,
        double cdaSide,
        double cdaTop,
        double rotorDrag,
        double batteryKwh,
        int batteryPacks,
        double figureOfMerit,
        double driveEfficiency,
        RateProfile rollPitchRates,
        RateProfile yawRates,
        double angleLimitDeg,
        double manualAngleDeg,
        double angleGain,
        double impactTolerance,
        double maxTakeoffMass,
        FramePoint nozzle,
        FramePoint lancePivot,
        FramePoint hosePort,
        List<FramePoint> sensors,
        NavLimits nav) {
    public static final double GRAVITY = 9.81;
    public static final double AIR_DENSITY = 1.225;
    public static final String WD4_LABEL = "WD-4";
    public static final double WD4_DIAGONAL = 0.895;
    public static final double WD4_PROP_DIAMETER = 0.533;
    public static final double WD4_THRUST_KGF = 16.5;
    public static final double WD4_COM_HEIGHT = 0.42;
    public static final double WD4_PROP_PLANE = 0.0675;
    public static final double WD4_SENSOR_HEIGHT = 0.005;
    public static final int[] WD4_ARM_DEG = {45, 135, 225, 315};

    public static CopterSpec wd4() {
        List<RotorSpec> rotors = new ArrayList<>();
        double arm = WD4_DIAGONAL * 0.5;
        for (int i = 0; i < WD4_ARM_DEG.length; i++) {
            double a = Math.toRadians(WD4_ARM_DEG[i]);
            rotors.add(new RotorSpec(arm * Math.sin(a), WD4_COM_HEIGHT + WD4_PROP_PLANE, -arm * Math.cos(a), i % 2 == 0 ? 1 : -1));
        }
        List<FramePoint> sensors = List.of(new FramePoint(0.0, WD4_SENSOR_HEIGHT, -0.16), new FramePoint(0.19, WD4_SENSOR_HEIGHT, 0.0),
                new FramePoint(0.0, WD4_SENSOR_HEIGHT, 0.16), new FramePoint(-0.19, WD4_SENSOR_HEIGHT, 0.0));
        NavLimits nav = new NavLimits(10.0, 0.75, 5.0, 4.0, 0.6, 4.0, 1.0, 2.5, 2.0, 6.0, 2.0, 1.5, 8.0, 1.0, 0.25, 1.0, 2.0);
        return new CopterSpec("wd4", WD4_LABEL, List.copyOf(rotors), WD4_COM_HEIGHT,
                4.3, 1.8, 0.55, 0.35, 0.35,
                0.40, 0.30, 0.45,
                WD4_PROP_DIAMETER, WD4_THRUST_KGF * GRAVITY / WD4_ARM_DEG.length, 0.022, 0.05, 0.2, 14.0,
                0.06, 0.07, 0.35, 0.02,
                2.0 * 0.24, 2, 0.70, 0.85,
                new RateProfile(60.0, 150.0, 0.3), new RateProfile(40.0, 60.0, 0.2),
                25.0, 30.0, 0.55, 3.0, 9.2,
                new FramePoint(0.0, -0.28, -0.85), new FramePoint(0.0, -0.28, -0.05), new FramePoint(0.0, -0.30, 0.0), sensors,
                nav);
    }

    public FramePoint sensor(ObstacleSide side) {
        return this.sensors.get(side.ordinal());
    }

    public double lanceLength() {
        return Math.hypot(this.nozzle.y() - this.lancePivot.y(), this.nozzle.z() - this.lancePivot.z());
    }

    public double lancePivotHeight() {
        return this.comHeight + this.lancePivot.y();
    }

    public FramePoint nozzleAt(double degrees) {
        double a = Math.toRadians(degrees);
        double base = Math.atan2(this.nozzle.y() - this.lancePivot.y(), this.lancePivot.z() - this.nozzle.z());
        double length = this.lanceLength();
        return new FramePoint(this.nozzle.x(), this.lancePivot.y() + length * Math.sin(base + a), this.lancePivot.z() - length * Math.cos(base + a));
    }

    public double emptyMass() {
        return this.centralMass + this.rotorUnitMass * this.rotors.size();
    }

    public double operatingMass() {
        return this.emptyMass() + this.payloadMass;
    }

    public double totalMaxThrust() {
        return this.rotorMaxThrust * this.rotors.size();
    }

    public double diskArea() {
        double r = this.rotorDiameter * 0.5;
        return Math.PI * r * r;
    }

    public double armLength() {
        double max = 0.0;
        for (RotorSpec rotor : this.rotors) {
            max = Math.max(max, Math.hypot(rotor.x(), rotor.z()));
        }
        return max;
    }

    public double tipRadius() {
        return this.armLength() + this.rotorDiameter * 0.5;
    }

    public double diagonal() {
        return this.armLength() * 2.0;
    }

    public double batteryJoules() {
        return this.batteryKwh * 3.6e6;
    }

    public double idleCommand() {
        return this.idle * this.idle;
    }
}
