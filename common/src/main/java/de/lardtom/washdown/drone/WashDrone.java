package de.lardtom.washdown.drone;

import de.lardtom.washdown.net.DroneState;
import de.lardtom.washdown.registry.WashdownItems;
import de.lardtom.washdown.remote.RemoteServer;
import de.lardtom.washdown.rules.WashdownRules;
import de.lardtom.washdown.sim.Controls;
import de.lardtom.washdown.sim.CopterSim;
import de.lardtom.washdown.sim.Environment;
import de.lardtom.washdown.sim.FlightMode;
import de.lardtom.washdown.sim.water.WaterPhysics;
import de.lardtom.washdown.water.DroneWater;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.LinearInterpolationHandler;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.jspecify.annotations.Nullable;

import java.util.Arrays;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntSupplier;

public class WashDrone extends VehicleEntity {
    public static final double TICK = 0.05;
    public static final int NO_PILOT = -1;
    public static final double GROUND_PROBE = 64.0;
    private static final EntityDataAccessor<Integer> DATA_PILOT = SynchedEntityData.defineId(WashDrone.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_SERIAL = SynchedEntityData.defineId(WashDrone.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Optional<BlockPos>> DATA_PUMP = SynchedEntityData.defineId(WashDrone.class, EntityDataSerializers.OPTIONAL_BLOCK_POS);
    private static final EntityDataAccessor<Float> DATA_WATER = SynchedEntityData.defineId(WashDrone.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> DATA_PUMP_BAR = SynchedEntityData.defineId(WashDrone.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Byte> DATA_NOZZLE = SynchedEntityData.defineId(WashDrone.class, EntityDataSerializers.BYTE);
    private static final SoundEvent CRASH = SoundEvent.createVariableRangeEvent(Identifier.parse("propwash:drone.crash"));
    public static Function<WashDrone, Controls> pilotInput = drone -> Controls.HOLD;
    public static IntSupplier localPlayerId = () -> Integer.MIN_VALUE;
    public static ImpactSink crashSink = (drone, excess) -> {
    };
    public static ImpactSink impactSink = (drone, deltaV) -> {
    };
    public static Consumer<WashDrone> menuOpener = drone -> {
    };

    private final DroneType droneType;
    private final CopterSim sim;
    private final DroneServer server;
    private final DroneSensors sensors;
    private final DroneWater water;
    private final Quaterniond orientation = new Quaterniond();
    private final Quaterniond orientationO = new Quaterniond();
    private final Quaterniond targetOrientation = new Quaterniond();
    private final float[] rotors;
    private final float[] rotorsTarget;
    private final float[] rotorAngle;
    private final float[] rotorAngleO;
    private final Vector3d scratch = new Vector3d();
    private boolean initialized;
    private boolean authoritative;
    private boolean armed;
    private FlightMode mode = FlightMode.POSITION;
    private boolean gpsLost;
    private boolean sensorsEnabled = true;
    private float battery = 1.0F;
    private int lerpSteps;
    private double groundDistance = GROUND_PROBE;
    private double powerAverage;

    public WashDrone(EntityType<?> type, Level level) {
        super(type, level);
        this.droneType = DroneType.WD4;
        this.sim = new CopterSim(this.droneType.spec());
        this.server = new DroneServer(this);
        this.sensors = new DroneSensors(this);
        this.water = new DroneWater(this);
        int count = this.sim.rotorCount();
        this.rotors = new float[count];
        this.rotorsTarget = new float[count];
        this.rotorAngle = new float[count];
        this.rotorAngleO = new float[count];
        for (int i = 0; i < count; i++) {
            this.rotorAngle[i] = i * 0.9F;
            this.rotorAngleO[i] = this.rotorAngle[i];
        }
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_PILOT, NO_PILOT);
        builder.define(DATA_SERIAL, 0);
        builder.define(DATA_PUMP, Optional.empty());
        builder.define(DATA_WATER, DroneWater.UNLIMITED);
        builder.define(DATA_PUMP_BAR, WaterPhysics.PUMP_DEFAULT);
        builder.define(DATA_NOZZLE, (byte) 0);
    }

    public DroneType droneType() {
        return this.droneType;
    }

    public CopterSim sim() {
        return this.sim;
    }

    public DroneServer server() {
        return this.server;
    }

    public DroneSensors sensors() {
        return this.sensors;
    }

    public DroneWater water() {
        return this.water;
    }

    public Optional<BlockPos> pumpPos() {
        return this.entityData.get(DATA_PUMP);
    }

    public void setPumpPos(Optional<BlockPos> value) {
        this.entityData.set(DATA_PUMP, value);
    }

    public float waterLeft() {
        return this.entityData.get(DATA_WATER);
    }

    public void setWaterLeft(float liters) {
        float value = liters < 0.0F ? DroneWater.UNLIMITED : liters;
        if (Math.abs(value - this.waterLeft()) > 0.01F || value == 0.0F && this.waterLeft() != 0.0F) {
            this.entityData.set(DATA_WATER, value);
        }
    }

    public int pumpBar() {
        return this.entityData.get(DATA_PUMP_BAR);
    }

    public void setPumpBar(int bar) {
        this.entityData.set(DATA_PUMP_BAR, bar);
    }

    public int nozzleBits() {
        return this.entityData.get(DATA_NOZZLE) & 0xFF;
    }

    public void setNozzleBits(int bits) {
        this.entityData.set(DATA_NOZZLE, (byte) (bits & 0x0F));
    }

    public int serial() {
        return this.entityData.get(DATA_SERIAL);
    }

    public void setSerial(int value) {
        this.entityData.set(DATA_SERIAL, Math.max(0, value));
    }

    public int ensureSerial() {
        int serial = this.serial();
        if (serial <= 0 && this.level() instanceof ServerLevel level) {
            serial = DroneSerials.allocate(level.getServer());
            this.setSerial(serial);
        }
        return serial;
    }

    public String label() {
        return DroneSerials.label(this.sim.spec().label(), this.level().isClientSide() ? this.serial() : this.ensureSerial());
    }

    @Override
    protected Component getTypeName() {
        return Component.literal(this.label());
    }

    public int pilotId() {
        return this.entityData.get(DATA_PILOT);
    }

    public void setPilotId(int id) {
        this.entityData.set(DATA_PILOT, id);
    }

    @Override
    public boolean isClientAuthoritative() {
        return this.pilotId() != NO_PILOT;
    }

    @Override
    protected boolean isLocalClientAuthoritative() {
        int pilot = this.pilotId();
        return pilot != NO_PILOT && pilot == localPlayerId.getAsInt();
    }

    @Override
    protected Item getDropItem() {
        return WashdownItems.wd4();
    }

    @Override
    protected InterpolationHandler createInterpolationHandler() {
        return LinearInterpolationHandler.create(this, 3);
    }

    @Override
    public boolean isPickable() {
        return !this.isRemoved();
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean canBeCollidedWith(@Nullable Entity other) {
        return false;
    }

    @Override
    public boolean causeFallDamage(double fallDistance, float damageModifier, DamageSource damageSource) {
        return false;
    }

    @Override
    protected void checkFallDamage(double ya, boolean onGround, BlockState onState, BlockPos pos) {
        this.resetFallDistance();
    }

    @Override
    protected boolean canAddPassenger(Entity passenger) {
        return false;
    }

    @Override
    public @Nullable LivingEntity getControllingPassenger() {
        return null;
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand, Vec3 location) {
        ItemStack stack = player.getItemInHand(hand);
        if (stack.is(Items.REDSTONE_BLOCK) && !this.armed) {
            if (this.level() instanceof ServerLevel) {
                this.server.charge(player, stack);
            }
            return InteractionResult.SUCCESS;
        }
        if (player.isSecondaryUseActive()) {
            if (this.level().isClientSide()) {
                menuOpener.accept(this);
            }
            return InteractionResult.SUCCESS;
        }
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer serverPlayer) {
            RemoteServer.onDroneClick(serverPlayer, this, stack);
        }
        return InteractionResult.SUCCESS;
    }

    public boolean canPickUp(Player player) {
        return !this.armed && this.onGround() && this.groundDistance < 0.3 && (this.pilotId() == NO_PILOT || this.pilotId() == player.getId());
    }

    public boolean pickUp(ServerPlayer player) {
        if (!this.canPickUp(player) || !(this.level() instanceof ServerLevel serverLevel)) {
            return false;
        }
        ItemStack item = new ItemStack(this.getDropItem());
        WashdownItems.writeBattery(item, this.battery);
        WashdownItems.writeSerial(item, this.serial());
        if (!player.getInventory().add(item)) {
            this.spawnAtLocation(serverLevel, item);
        }
        this.discard();
        return true;
    }

    public void initFromItem(float yaw, float charge) {
        this.setYRot(yaw);
        this.battery = charge;
        this.sim.setEnergyFraction(charge);
        this.sim.resetLevel(yaw);
        this.orientation.set(this.sim.orientation());
        this.orientationO.set(this.orientation);
        this.targetOrientation.set(this.orientation);
        this.initialized = true;
    }

    @Override
    public void tick() {
        if (this.getHurtTime() > 0) {
            this.setHurtTime(this.getHurtTime() - 1);
        }
        if (this.getDamage() > 0.0F) {
            this.setDamage(this.getDamage() - 1.0F);
        }
        super.tick();
        if (!this.initialized) {
            this.sim.resetLevel(this.getYRot());
            this.orientation.set(this.sim.orientation());
            this.targetOrientation.set(this.orientation);
            this.initialized = true;
        }
        this.orientationO.set(this.orientation);
        System.arraycopy(this.rotorAngle, 0, this.rotorAngleO, 0, this.rotorAngle.length);
        boolean local = this.isLocalInstanceAuthoritative();
        if (!local) {
            this.groundDistance = this.measureGround();
        }
        this.water.tick(local);
        if (local) {
            if (!this.authoritative) {
                this.takeOver();
            }
            Controls controls = this.level().isClientSide() ? pilotInput.apply(this) : this.server.failsafeControls();
            this.simulate(controls);
        } else if (this.level().isClientSide()) {
            if (this.lerpSteps > 0) {
                this.orientation.slerp(this.targetOrientation, 1.0 / this.lerpSteps);
                for (int i = 0; i < this.rotors.length; i++) {
                    this.rotors[i] += (this.rotorsTarget[i] - this.rotors[i]) / this.lerpSteps;
                }
                this.lerpSteps--;
            }
        }
        this.water.afterTick(local);
        this.authoritative = local;
        if (this.level() instanceof ServerLevel serverLevel) {
            this.ensureSerial();
            this.water.serverTick(serverLevel);
            this.server.tick(serverLevel, local);
        }
        if (this.level().isClientSide()) {
            double rps = this.droneType.rotorRevsPerSecond();
            for (int i = 0; i < this.rotors.length; i++) {
                int spin = this.sim.spec().rotors().get(i).spin();
                this.rotorAngle[i] += (float) (spin * this.rotors[i] * rps * Math.PI * 2.0 * TICK);
            }
        }
    }

    void takeOver() {
        this.sim.setOrientation(this.orientation);
        Vec3 motion = this.getDeltaMovement();
        this.sim.setVelocity(new Vector3d(motion.x / TICK, motion.y / TICK, motion.z / TICK));
        this.sim.setOmega(new Vector3d());
        this.sim.setEnergyFraction(this.battery);
        this.sim.setSensorsEnabled(this.sensorsEnabled);
        if (this.gpsLost) {
            this.sim.gps().forceLost();
        }
        this.sim.forceMode(this.mode);
        this.sim.forceArmed(this.armed);
        this.sim.setPosition(this.getX(), this.getY(), this.getZ());
        this.sim.nav().reset();
        this.sensors.reset();
        for (int i = 0; i < this.rotors.length; i++) {
            this.sim.setRotorSpeed(i, this.rotors[i]);
        }
    }

    private void simulate(Controls controls) {
        this.groundDistance = this.measureGround();
        this.sim.setPosition(this.getX(), this.getY(), this.getZ());
        Environment env = this.sensors.sense(this.sim, this.groundDistance, this.onGround());
        this.sim.tick(controls, env, TICK);
        Vector3d wanted = this.sim.displacement();
        Vec3 before = this.position();
        this.move(MoverType.SELF, new Vec3(wanted.x, wanted.y, wanted.z));
        Vec3 actual = this.position().subtract(before);
        double impact = this.sim.resolveCollision(new Vector3d(actual.x, actual.y, actual.z), TICK);
        Vector3d v = this.sim.velocity();
        this.setDeltaMovement(v.x * TICK, v.y * TICK, v.z * TICK);
        this.orientation.set(this.sim.orientation());
        this.setYRot(this.headingDegrees(this.orientation));
        this.battery = (float) this.sim.energyFraction();
        this.armed = this.sim.armed();
        this.mode = this.sim.mode();
        this.gpsLost = this.sim.gps().lost();
        this.sensorsEnabled = this.sim.sensorsEnabled();
        this.powerAverage = this.sim.powerAverage();
        for (int i = 0; i < this.rotors.length; i++) {
            this.rotors[i] = (float) this.sim.rotorSpeed(i);
        }
        if (impact > this.sim.spec().impactTolerance()) {
            if (this.level().isClientSide()) {
                impactSink.impact(this, (float) impact);
            } else if (this.level() instanceof ServerLevel serverLevel) {
                this.applyImpact(serverLevel, (float) impact);
            }
        }
    }

    public void applyImpact(ServerLevel level, float deltaV) {
        float excess = deltaV - (float) this.sim.spec().impactTolerance();
        if (excess <= 0.0F) {
            return;
        }
        crashSink.impact(this, excess);
        level.playSound(null, this.getX(), this.getY(), this.getZ(), CRASH, SoundSource.NEUTRAL, Math.min(3.0F, 0.6F + excess * 0.15F), 0.45F);
        this.setDamage(this.getDamage() + excess * 3.0F);
        if (this.getDamage() > 60.0F) {
            this.destroy(level, this.getDropItem());
        }
    }

    private double measureGround() {
        Vec3 from = this.position().add(0.0, 0.1, 0.0);
        Vec3 to = from.add(0.0, -GROUND_PROBE, 0.0);
        BlockHitResult hit = this.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, this));
        return hit.getType() == HitResult.Type.MISS ? GROUND_PROBE : Math.max(0.0, from.y - hit.getLocation().y - 0.1);
    }

    public DroneState state() {
        byte[] bytes = new byte[Math.min(DroneState.MAX_ROTORS, this.rotors.length)];
        for (int i = 0; i < bytes.length; i++) {
            bytes[i] = (byte) Math.round(Mth.clamp(this.rotors[i], 0.0F, 1.0F) * 255.0F);
        }
        Vec3 v = this.getDeltaMovement();
        int flags = (this.armed ? DroneState.ARMED : 0) | (this.gpsLost ? DroneState.GPS_LOST : 0) | (this.sensorsEnabled ? 0 : DroneState.SENSORS_OFF)
                | this.water.flags();
        return new DroneState(this.getId(), this.getX(), this.getY(), this.getZ(), (float) (v.x / TICK), (float) (v.y / TICK), (float) (v.z / TICK),
                (float) this.orientation.x, (float) this.orientation.y, (float) this.orientation.z, (float) this.orientation.w, bytes, flags,
                this.mode.ordinal(), this.battery, this.water.lance());
    }

    public void applyRemoteState(DroneState state, boolean snap) {
        this.targetOrientation.set(state.qx(), state.qy(), state.qz(), state.qw()).normalize();
        byte[] bytes = state.rotors();
        for (int i = 0; i < this.rotorsTarget.length && i < bytes.length; i++) {
            this.rotorsTarget[i] = (bytes[i] & 0xFF) / 255.0F;
        }
        this.armed = state.has(DroneState.ARMED);
        this.gpsLost = state.has(DroneState.GPS_LOST);
        this.sensorsEnabled = !state.has(DroneState.SENSORS_OFF);
        this.mode = FlightMode.byId(state.mode());
        this.battery = Mth.clamp(state.battery(), 0.0F, 1.0F);
        this.water.applyRemote(state);
        this.lerpSteps = 3;
        if (snap || !this.level().isClientSide()) {
            this.orientation.set(this.targetOrientation);
            System.arraycopy(this.rotorsTarget, 0, this.rotors, 0, this.rotors.length);
            this.lerpSteps = 0;
        }
    }

    public void resetTo(DroneState state) {
        this.setPos(state.x(), state.y(), state.z());
        this.setDeltaMovement(state.vx() * TICK, state.vy() * TICK, state.vz() * TICK);
        this.applyRemoteState(state, true);
        this.authoritative = false;
    }

    public void forceTakeOver() {
        this.authoritative = false;
    }

    public void setBattery(float value) {
        this.battery = Mth.clamp(value, 0.0F, 1.0F);
        this.sim.setEnergyFraction(this.battery);
    }

    public void setArmedState(boolean value) {
        this.armed = value;
    }

    public void setModeState(FlightMode value) {
        this.mode = value;
    }

    public void setSensorState(boolean enabled) {
        this.sensorsEnabled = enabled;
        this.sim.setSensorsEnabled(enabled);
    }

    public boolean sensorFalseAlarm(double seconds) {
        if (!WashdownRules.sensorFalseAlarms(this.level()) || !this.isLocalInstanceAuthoritative()) {
            return false;
        }
        return this.sim.sensorFalseAlarm(seconds);
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        output.putFloat("Battery", this.battery);
        output.putBoolean("Armed", this.armed);
        output.putInt("Mode", this.mode.ordinal());
        output.putInt("Serial", this.serial());
        output.putBoolean("SensorsOff", !this.sensorsEnabled);
        output.putFloat("QX", (float) this.orientation.x);
        output.putFloat("QY", (float) this.orientation.y);
        output.putFloat("QZ", (float) this.orientation.z);
        output.putFloat("QW", (float) this.orientation.w);
        output.putFloat("Rotor", this.rotors.length == 0 ? 0.0F : this.rotors[0]);
        this.pumpPos().ifPresent(pos -> output.putLong("Pump", pos.asLong()));
        output.putByte("Nozzle", (byte) this.nozzleBits());
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        this.battery = Mth.clamp(input.getFloatOr("Battery", 1.0F), 0.0F, 1.0F);
        this.sim.setEnergyFraction(this.battery);
        this.armed = input.getBooleanOr("Armed", false);
        this.mode = FlightMode.byId(input.getIntOr("Mode", 0));
        this.setSerial(input.getIntOr("Serial", 0));
        this.sensorsEnabled = !input.getBooleanOr("SensorsOff", false);
        Quaternionf q = new Quaternionf(input.getFloatOr("QX", 0.0F), input.getFloatOr("QY", 0.0F), input.getFloatOr("QZ", 0.0F), input.getFloatOr("QW", 1.0F));
        if (q.lengthSquared() > 1.0e-4F) {
            this.orientation.set(q.x, q.y, q.z, q.w).normalize();
            this.orientationO.set(this.orientation);
            this.targetOrientation.set(this.orientation);
            this.initialized = true;
        }
        float rotor = Mth.clamp(input.getFloatOr("Rotor", 0.0F), 0.0F, 1.0F);
        Arrays.fill(this.rotors, this.armed ? rotor : 0.0F);
        this.setPumpPos(input.getLong("Pump").map(BlockPos::of));
        this.setNozzleBits(input.getByteOr("Nozzle", (byte) 0));
        this.authoritative = false;
    }

    public Quaterniond orientation() {
        return this.orientation;
    }

    public void setOrientationState(Quaterniond q) {
        this.orientation.set(q);
        this.targetOrientation.set(q);
    }

    public Quaterniond renderOrientationD(float partialTick) {
        return new Quaterniond(this.orientationO).slerp(this.orientation, partialTick);
    }

    public void renderOrientation(float partialTick, Quaternionf out) {
        Quaterniond q = this.renderOrientationD(partialTick);
        out.set((float) q.x, (float) q.y, (float) q.z, (float) q.w);
    }

    public Vec3 renderBodyPoint(double x, double y, double z, Quaterniond q, float partialTick) {
        double com = this.comHeight();
        Vector3d p = q.transform(new Vector3d(x, y - com, z));
        return new Vec3(Mth.lerp(partialTick, this.xo, this.getX()) + p.x, Mth.lerp(partialTick, this.yo, this.getY()) + com + p.y,
                Mth.lerp(partialTick, this.zo, this.getZ()) + p.z);
    }

    public Vec3 bodyPoint(double x, double y, double z, Quaterniond q) {
        double com = this.comHeight();
        this.scratch.set(x, y - com, z);
        q.transform(this.scratch);
        return new Vec3(this.getX() + this.scratch.x, this.getY() + com + this.scratch.y, this.getZ() + this.scratch.z);
    }

    public float rotorAngle(int index, float partialTick) {
        return Mth.lerp(partialTick, this.rotorAngleO[index], this.rotorAngle[index]);
    }

    public float rotorSpeed(int index) {
        return this.rotors[index];
    }

    public int rotorCount() {
        return this.rotors.length;
    }

    public boolean armed() {
        return this.armed;
    }

    public FlightMode mode() {
        return this.mode;
    }

    public boolean gpsLost() {
        return this.gpsLost;
    }

    public boolean sensorsEnabled() {
        return this.sensorsEnabled;
    }

    public float battery() {
        return this.battery;
    }

    public double groundDistance() {
        return this.groundDistance;
    }

    public double powerAverage() {
        return this.powerAverage;
    }

    public double comHeight() {
        return this.sim.spec().comHeight();
    }

    public float headingDegrees(Quaterniond q) {
        Vector3d f = q.transform(new Vector3d(0.0, 0.0, -1.0));
        if (f.x * f.x + f.z * f.z < 1.0e-6) {
            return this.getYRot();
        }
        return (float) Math.toDegrees(Math.atan2(-f.x, f.z));
    }

    public interface ImpactSink {
        void impact(WashDrone drone, float deltaV);
    }
}
