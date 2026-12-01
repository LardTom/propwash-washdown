package de.lardtom.washdown.drone;

import de.lardtom.washdown.rules.WashdownRules;
import de.lardtom.washdown.sim.Clearance;
import de.lardtom.washdown.sim.CopterSim;
import de.lardtom.washdown.sim.Environment;
import de.lardtom.washdown.sim.FramePoint;
import de.lardtom.washdown.sim.ObstacleSide;
import de.lardtom.washdown.sim.sense.SensorCone;
import de.lardtom.washdown.sim.sense.RayCaster;
import de.lardtom.washdown.sim.sense.SkyCone;
import de.lardtom.washdown.sim.sense.WallProbe;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;
import org.joml.Vector3dc;

public final class DroneSensors {
    public static final int SKY_INTERVAL = 10;
    public static final int SENSOR_INTERVAL = 2;
    public static final double WALL_REACH = 1.6;
    public static final double WIND_TURN_TICKS = 48000.0;

    private final WashDrone drone;
    private final Vector3d origin = new Vector3d();
    private final Vector3d forward = new Vector3d();
    private int age;
    private double sky = 1.0;
    private Clearance clearance = Clearance.NONE;
    private WallProbe.Hit wall = WallProbe.Hit.NONE;
    private Environment last = Environment.AIR;

    DroneSensors(WashDrone drone) {
        this.drone = drone;
    }

    public Environment sense(CopterSim sim, double groundDistance, boolean onGround) {
        Level level = this.drone.level();
        RayCaster caster = this::cast;
        boolean first = this.age == 0;
        if (first || this.age % SKY_INTERVAL == 0) {
            this.sky = WashdownRules.gpsShadow(level) ? SkyCone.scan(caster, sim.pointWorld(new FramePoint(0.0, 0.3, 0.0), this.origin)) : 1.0;
        }
        if (sim.sensorsEnabled()) {
            sim.forwardHorizontal(this.forward);
            double floorY = sim.position().y - groundDistance;
            for (ObstacleSide side : ObstacleSide.values()) {
                if (first || (this.age + side.ordinal()) % SENSOR_INTERVAL == 0) {
                    this.clearance = this.clearance.with(side, this.scan(caster, sim, side, floorY));
                }
            }
        } else {
            this.clearance = Clearance.NONE;
        }
        this.wall = WashdownRules.wallEffect(level) ? WallProbe.scan(caster, sim.pointWorld(FramePoint.CENTER, this.origin), sim.spec().tipRadius(), WALL_REACH)
                : WallProbe.Hit.NONE;
        this.age++;
        double speed = WashdownRules.windSpeed(level);
        double angle = 2.0 * Math.PI * (level.getGameTime() / WIND_TURN_TICKS + 0.13);
        this.last = new Environment(groundDistance, onGround, false, this.sky, speed * Math.cos(angle), speed * Math.sin(angle), this.wall.distance(),
                this.wall.towardX(), this.wall.towardZ(), this.clearance, WashdownRules.brakeDistance(level));
        return this.last;
    }

    private double scan(RayCaster caster, CopterSim sim, ObstacleSide side, double floorY) {
        double fx = this.forward.x;
        double fz = this.forward.z;
        double dx = side.bodyX() * -fz - side.bodyZ() * fx;
        double dz = side.bodyX() * fx - side.bodyZ() * fz;
        sim.pointWorld(sim.spec().sensor(side), this.origin);
        return SensorCone.scan(caster, this.origin, dx, dz, this.origin.y - floorY);
    }

    public Environment last() {
        return this.last;
    }

    public void reset() {
        this.age = 0;
    }

    private double cast(Vector3dc from, Vector3dc dir, double max) {
        Vec3 start = new Vec3(from.x(), from.y(), from.z());
        Vec3 end = start.add(dir.x() * max, dir.y() * max, dir.z() * max);
        BlockHitResult hit = this.drone.level().clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this.drone));
        return hit.getType() == HitResult.Type.MISS ? max : hit.getLocation().distanceTo(start);
    }
}
