package de.lardtom.washdown.sim;

public record NavLimits(double maxSpeed, double stickExpo, double maxClimb, double maxSink, double landingSink, double slowZone, double positionGain,
                        double velocityGain, double velocityIntegral, double integralLimit, double climbGain, double climbIntegral,
                        double climbIntegralLimit, double altitudeGain, double brakeMargin, double brakeGain, double brakeDecel) {
}
