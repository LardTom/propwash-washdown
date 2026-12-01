package de.lardtom.washdown.water;

import de.lardtom.washdown.drone.WashDrone;
import de.lardtom.washdown.net.DroneState;
import de.lardtom.washdown.rules.WashdownRules;
import de.lardtom.washdown.sim.CopterSpec;
import de.lardtom.washdown.sim.FramePoint;
import de.lardtom.washdown.sim.PointLoad;
import de.lardtom.washdown.sim.RotorSpec;
import de.lardtom.washdown.sim.tether.Obstacles;
import de.lardtom.washdown.sim.water.HoseChain;
import de.lardtom.washdown.sim.water.LanceAngle;
import de.lardtom.washdown.sim.water.Nozzle;
import de.lardtom.washdown.sim.water.SprayMode;
import de.lardtom.washdown.sim.water.SprayStage;
import de.lardtom.washdown.sim.water.SprayValve;
import de.lardtom.washdown.sim.water.WaterPhysics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.jspecify.annotations.Nullable;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Random;

public final class DroneWater {
    public static final double TICK = WashDrone.TICK;
    public static final double FALSE_ALARM_NEAR = 1.0 / 40.0;
    public static final double FALSE_ALARM_FAR = 1.0 / 120.0;
    public static final double NEAR_WALL = 6.0;
    public static final double OBSTACLE_REACH = 1.2;
    public static final int MAX_OBSTACLES = 48;
    public static final double TEAR_MARGIN = 4.0;
    public static final double LOOP_GROUND = 2.5;
    public static final int RECENT_TICKS = 40;
    public static final int HIT_GRACE_TICKS = 40;
    public static final double BUDGET_MARGIN = 1.3;
    public static final float UNLIMITED = -1.0F;
    public static final double SERVO_DPS = 60.0;

    private final WashDrone drone;
    private final HoseChain hose;
    private final PointLoad recoil;
    private final SprayValve valve = new SprayValve();
    private final HitFilter filter = new HitFilter();
    private final Random random = new Random();
    private final double[] recentBar = new double[RECENT_TICKS];
    private final double[] recentFlow = new double[RECENT_TICKS];
    private final double[] rotorX;
    private final double[] rotorZ;
    private final Vector3d vec = new Vector3d();
    private final Vector3d port = new Vector3d();
    private double[] obstacleBuffer = new double[6 * MAX_OBSTACLES];
    private SprayStage stage = SprayStage.OFF;
    private boolean foam;
    private float lance;
    private float lanceO;
    private float lanceShown;
    private float lanceTarget;
    private @Nullable BlockPos attached;
    private boolean loop;
    private int recentIndex;
    private int lastSprayTick = -10000;
    private double height;
    private double drawn;
    private WaterPhysics.Flow target = WaterPhysics.Flow.NONE;

    public DroneWater(WashDrone drone) {
        this.drone = drone;
        CopterSpec spec = drone.sim().spec();
        this.hose = new HoseChain(spec.hosePort());
        this.recoil = PointLoad.body(spec.lancePivot());
        this.rotorX = new double[spec.rotors().size()];
        this.rotorZ = new double[spec.rotors().size()];
        drone.sim().addLoad(this.hose);
        drone.sim().addLoad(this.recoil);
    }

    public HoseChain hose() {
        return this.hose;
    }

    public SprayValve valve() {
        return this.valve;
    }

    public HitFilter filter() {
        return this.filter;
    }

    public SprayStage stage() {
        return this.stage;
    }

    public boolean foam() {
        return this.foam;
    }

    public float lance() {
        return this.lance;
    }

    public float lance(float partialTick) {
        return Mth.lerp(partialTick, this.lanceO, this.lanceShown);
    }

    public float lanceTarget() {
        return this.lanceTarget;
    }

    public double lanceLowest() {
        CopterSpec spec = this.drone.sim().spec();
        double ground = Math.max(0.0, this.drone.groundDistance());
        return LanceAngle.lowest(ground, spec.lancePivotHeight(), spec.lanceLength());
    }

    public SprayMode mode() {
        return SprayMode.of(this.stage, this.foam);
    }

    public Nozzle nozzle() {
        return Nozzle.byId(this.drone.nozzleBits() & 3);
    }

    public int presetIndex() {
        return this.drone.nozzleBits() >> 2 & 3;
    }

    public double presetAngle() {
        return LanceAngle.PRESETS[this.presetIndex()];
    }

    public static int bits(Nozzle nozzle, int preset) {
        return nozzle.ordinal() & 3 | (Mth.clamp(preset, 0, LanceAngle.PRESETS.length - 1) & 3) << 2;
    }

    public boolean connected() {
        return this.drone.pumpPos().isPresent();
    }

    public boolean attached() {
        return this.attached != null;
    }

    public boolean loop() {
        return this.loop;
    }

    public boolean taut() {
        return this.attached != null && this.hose.taut();
    }

    public double drawn() {
        return this.drawn;
    }

    public double height() {
        return this.height;
    }

    public WaterPhysics.Flow target() {
        return this.target;
    }

    public boolean heightLimited() {
        SprayMode mode = this.mode();
        return this.target.limited() && mode.active()
                && this.drone.pumpBar() >= WaterPhysics.pumpNeed(mode, 0.0, WashdownRules.hoseLength(this.drone.level()));
    }

    public boolean waterAvailable() {
        return this.connected() && this.drone.waterLeft() != 0.0F;
    }

    public boolean sprayedRecently() {
        return this.drone.tickCount - this.lastSprayTick <= HIT_GRACE_TICKS;
    }

    public void setPilotInput(SprayStage value, boolean foamOn, double lanceDegrees) {
        this.stage = value;
        this.foam = foamOn;
        this.lanceTarget = (float) LanceAngle.clamp(lanceDegrees);
    }

    public int flags() {
        return (this.stage == SprayStage.OFF ? 0 : DroneState.SPRAY) | (this.stage == SprayStage.HIGH ? DroneState.SPRAY_HIGH : 0)
                | (this.foam ? DroneState.FOAM : 0);
    }

    public void applyRemote(DroneState state) {
        this.stage = SprayStage.of(state.has(DroneState.SPRAY), state.has(DroneState.SPRAY_HIGH));
        this.foam = state.has(DroneState.FOAM);
        this.lance = Float.isFinite(state.lance()) ? (float) LanceAngle.clamp(state.lance()) : 0.0F;
        this.lanceTarget = this.lance;
    }

    public void stopSpray() {
        this.stage = SprayStage.OFF;
        this.foam = false;
        this.lanceTarget = (float) this.presetAngle();
    }

    public void tick(boolean authoritative) {
        Level level = this.drone.level();
        double lowest = this.lanceLowest();
        double step = SERVO_DPS * TICK;
        if (authoritative) {
            double want = Math.max(lowest, this.lanceTarget);
            this.lance = (float) (this.lance + Mth.clamp(want - this.lance, -step, step));
        }
        this.lance = (float) Math.max(lowest, LanceAngle.clamp(this.lance));
        this.lanceO = this.lanceShown;
        this.lanceShown = authoritative ? this.lance : (float) (this.lanceShown + Mth.clamp(this.lance - this.lanceShown, -step, step));
        double length = WashdownRules.hoseLength(level);
        Optional<BlockPos> pump = this.drone.pumpPos();
        if (pump.isPresent()) {
            BlockPos pos = pump.get();
            Vec3 outlet = PumpBlock.outlet(level.getBlockState(pos), pos);
            this.vec.set(outlet.x, outlet.y, outlet.z);
            if (!pos.equals(this.attached)) {
                this.hose.attach(this.vec, length, this.portWorld(this.port));
                this.attached = pos;
            } else {
                this.hose.moveAnchor(this.vec);
                if (this.hose.length() != length) {
                    this.hose.setLength(length);
                }
            }
        } else if (this.attached != null) {
            this.hose.detach();
            this.attached = null;
        }
        SprayMode mode = this.mode();
        Vector3d nozzle = this.nozzleWorld(new Vector3d());
        this.height = this.attached == null ? 0.0 : nozzle.y - this.hose.anchor().y();
        this.target = this.attached == null ? WaterPhysics.Flow.NONE : WaterPhysics.solve(mode, this.drone.pumpBar(), this.height, length);
        this.valve.update(mode, this.target, this.waterAvailable(), WashdownRules.softStart(level), this.nozzle().axialShare(), TICK);
        double a = Math.toRadians(this.lance);
        double f = this.valve.recoil();
        this.recoil.set(0.0, -f * Math.sin(a), f * Math.cos(a));
        this.recentBar[this.recentIndex] = this.valve.bar();
        this.recentFlow[this.recentIndex] = this.valve.flow();
        this.recentIndex = (this.recentIndex + 1) % RECENT_TICKS;
        if (this.valve.spraying()) {
            this.lastSprayTick = this.drone.tickCount;
        }
        if (this.attached != null) {
            this.gatherObstacles(level);
            this.hose.beginTick();
        }
        if (authoritative && this.valve.spraying()) {
            this.falseAlarm();
        }
    }

    public void afterTick(boolean simulated) {
        if (this.attached == null) {
            this.loop = false;
            return;
        }
        if (!simulated) {
            this.hose.stepKinematic(TICK, this.portWorld(this.port));
        }
        this.hose.endTick();
        this.loop = (this.drone.isLocalInstanceAuthoritative() || !this.drone.level().isClientSide()) && this.drone.armed()
                && this.drone.groundDistance() < LOOP_GROUND && this.loopUnder();
    }

    private boolean loopUnder() {
        CopterSpec spec = this.drone.sim().spec();
        List<RotorSpec> rotors = spec.rotors();
        Quaterniond q = this.drone.orientation();
        for (int i = 0; i < rotors.size(); i++) {
            RotorSpec r = rotors.get(i);
            Vec3 p = this.drone.bodyPoint(r.x(), r.y(), r.z(), q);
            this.rotorX[i] = p.x;
            this.rotorZ[i] = p.z;
        }
        double floor = this.drone.getY() - this.drone.groundDistance();
        return this.hose.loopUnder(this.rotorX, this.rotorZ, rotors.size(), spec.rotorDiameter() * 0.55, floor);
    }

    private void falseAlarm() {
        double range = this.drone.sim().clearance().front();
        double rate = range < NEAR_WALL ? FALSE_ALARM_NEAR : FALSE_ALARM_FAR;
        if (this.random.nextDouble() < rate * TICK) {
            this.drone.sensorFalseAlarm(0.4 + this.random.nextDouble() * 0.8);
        }
    }

    private void gatherObstacles(Level level) {
        for (int i = 1; i < this.hose.nodes(); i++) {
            double x = this.hose.x(i);
            double y = this.hose.y(i);
            double z = this.hose.z(i);
            AABB region = new AABB(x - OBSTACLE_REACH, y - OBSTACLE_REACH, z - OBSTACLE_REACH, x + OBSTACLE_REACH, y + OBSTACLE_REACH,
                    z + OBSTACLE_REACH);
            int count = 0;
            for (VoxelShape voxel : level.getBlockCollisions(null, region)) {
                for (AABB box : voxel.toAabbs()) {
                    if (count >= MAX_OBSTACLES) {
                        break;
                    }
                    int o = count * 6;
                    this.obstacleBuffer[o] = box.minX;
                    this.obstacleBuffer[o + 1] = box.minY;
                    this.obstacleBuffer[o + 2] = box.minZ;
                    this.obstacleBuffer[o + 3] = box.maxX;
                    this.obstacleBuffer[o + 4] = box.maxY;
                    this.obstacleBuffer[o + 5] = box.maxZ;
                    count++;
                }
                if (count >= MAX_OBSTACLES) {
                    break;
                }
            }
            this.hose.setObstacles(i, count == 0 ? Obstacles.NONE : Obstacles.of(this.obstacleBuffer, count));
        }
    }

    public void serverTick(ServerLevel level) {
        Optional<BlockPos> pump = this.drone.pumpPos();
        if (pump.isEmpty()) {
            return;
        }
        BlockPos pos = pump.get();
        if (!(level.getBlockEntity(pos) instanceof PumpBlockEntity be)) {
            this.disconnect(level, "washdown.water.status.pump_gone");
            return;
        }
        Vec3 outlet = be.outlet();
        if (this.portWorld(this.port).distance(outlet.x, outlet.y, outlet.z) > WashdownRules.hoseLength(level) + TEAR_MARGIN) {
            this.disconnect(level, "washdown.water.status.hose_torn");
            return;
        }
        double liters = this.valve.flow() / 60.0 * TICK;
        double drawn = liters > 0.0 ? be.draw(liters) : 0.0;
        this.drawn += drawn;
        this.drone.setWaterLeft(be.unlimited() ? UNLIMITED : (float) be.water());
        this.drone.setPumpBar(be.pressure());
        double cap = WaterPhysics.kilogramsPerSecond(SprayMode.HIGH.flow()) * HitFilter.BUDGET_SECONDS;
        this.filter.refill(drawn * BUDGET_MARGIN, cap);
    }

    public void connect(BlockPos pos, PumpBlockEntity be) {
        this.drone.setPumpPos(Optional.of(pos.immutable()));
        this.drone.setWaterLeft(be.unlimited() ? UNLIMITED : (float) be.water());
        this.drone.setPumpBar(be.pressure());
    }

    public void disconnect(ServerLevel level, @Nullable String messageKey) {
        if (this.drone.pumpPos().isEmpty()) {
            return;
        }
        this.drone.setPumpPos(Optional.empty());
        ServerPlayer pilot = this.drone.server().pilot(level);
        if (pilot != null && messageKey != null) {
            pilot.sendOverlayMessage(Component.translatable(messageKey));
        }
    }

    public int acceptHits(ServerLevel level, ServerPlayer pilot, List<JetHit> hits) {
        if (this.attached == null || !this.sprayedRecently() || hits.isEmpty()) {
            return 0;
        }
        Vector3d n = this.nozzleWorld(new Vector3d());
        double maxBar = Arrays.stream(this.recentBar).max().orElse(0.0);
        double maxFlow = Arrays.stream(this.recentFlow).max().orElse(0.0);
        List<JetHit> ok = this.filter.filter(level.getGameTime(), hits, new Vec3(n.x, n.y, n.z), maxBar, maxFlow / 60.0 * TICK);
        if (!ok.isEmpty()) {
            Cleaning.sink.apply(level, pilot, ok);
        }
        return ok.size();
    }

    public Vector3d portWorld(Vector3d out) {
        return this.bodyPoint(this.drone.sim().spec().hosePort(), this.drone.orientation(), out);
    }

    public Vector3d nozzleWorld(Vector3d out) {
        return this.bodyPoint(this.drone.sim().spec().nozzleAt(this.lance), this.drone.orientation(), out);
    }

    public Vector3d bodyPoint(FramePoint point, Quaterniond q, Vector3d out) {
        Vec3 p = this.drone.bodyPoint(point.x(), point.y() + this.drone.comHeight(), point.z(), q);
        return out.set(p.x, p.y, p.z);
    }

    public Vector3d jetDirection(Quaterniond q, Vector3d out) {
        double a = Math.toRadians(this.lance);
        return q.transform(out.set(0.0, Math.sin(a), -Math.cos(a)));
    }
}
