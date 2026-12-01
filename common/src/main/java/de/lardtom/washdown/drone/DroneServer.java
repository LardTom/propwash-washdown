package de.lardtom.washdown.drone;

import de.lardtom.washdown.net.DroneState;
import de.lardtom.washdown.net.DroneStateS2C;
import de.lardtom.washdown.platform.Services;
import de.lardtom.washdown.remote.RemoteItems;
import de.lardtom.washdown.remote.RemoteRules;
import de.lardtom.washdown.sim.Controls;
import de.lardtom.washdown.sim.CopterSim;
import de.lardtom.washdown.sim.FlightMode;
import de.lardtom.washdown.sim.NavController;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.jspecify.annotations.Nullable;

public final class DroneServer {
    public static final int PILOT_TIMEOUT_TICKS = 30;
    public static final double LINK_RANGE = 160.0;
    public static final int FAILSAFE_HOVER_TICKS = 20 * 30;
    public static final float FAILSAFE_LOW_BATTERY = 0.15F;
    public static final double FAILSAFE_SINK = 0.8;
    public static final double MAX_STEP_PER_TICK = 3.0;
    private static final int CORRECTION_COOLDOWN = 10;

    private final WashDrone drone;
    private final RemoteRules.Away away = new RemoteRules.Away();
    private int lastPilotPacket;
    private int lastCorrection = -1000;
    private int lastReportedImpact = -1000;
    private int failsafeTicks;
    private double observedSpeed;
    private Vec3 lastPos = Vec3.ZERO;

    DroneServer(WashDrone drone) {
        this.drone = drone;
    }

    public void tick(ServerLevel level, boolean authoritative) {
        if (!authoritative) {
            Vec3 now = this.drone.position();
            this.observedSpeed = Math.max(Math.min(now.subtract(this.lastPos).length() / WashDrone.TICK, 150.0), this.observedSpeed * 0.8);
            this.lastPos = now;
            if (this.drone.tickCount - this.lastPilotPacket > PILOT_TIMEOUT_TICKS) {
                ServerPlayer pilot = this.pilot(level);
                this.unlink(pilot, "washdown.status.signal_lost");
            }
        } else {
            this.lastPos = this.drone.position();
        }
        ServerPlayer pilot = this.pilot(level);
        if (this.drone.pilotId() != WashDrone.NO_PILOT && (pilot == null || pilot.isRemoved() || pilot.level() != level
                || pilot.distanceTo(this.drone) > LINK_RANGE * 1.5)) {
            this.unlink(pilot, "washdown.status.signal_lost");
        } else if (pilot != null && this.drone.pilotId() != WashDrone.NO_PILOT
                && this.away.tick(RemoteItems.boundTo(pilot.getMainHandItem(), this.drone.getUUID()))) {
            this.unlink(pilot, "washdown.remote.put_away");
        }
        Services.PLATFORM.sendToTrackingExcept(this.drone, pilot, new DroneStateS2C(this.drone.state(), false));
    }

    public @Nullable ServerPlayer pilot(ServerLevel level) {
        int id = this.drone.pilotId();
        if (id == WashDrone.NO_PILOT) {
            return null;
        }
        return level.getEntity(id) instanceof ServerPlayer player ? player : null;
    }

    public boolean link(Player player) {
        if (!(player instanceof ServerPlayer serverPlayer) || player.isSpectator()) {
            return false;
        }
        if (this.drone.pilotId() != WashDrone.NO_PILOT && this.drone.pilotId() != player.getId()) {
            serverPlayer.sendOverlayMessage(Component.translatable("washdown.status.busy"));
            return false;
        }
        if (player.distanceTo(this.drone) > LINK_RANGE) {
            serverPlayer.sendOverlayMessage(Component.translatable("washdown.status.too_far"));
            return false;
        }
        if (this.drone.level() instanceof ServerLevel level) {
            for (WashDrone other : level.getEntitiesOfClass(WashDrone.class, player.getBoundingBox().inflate(LINK_RANGE * 2.0))) {
                if (other != this.drone && other.pilotId() == player.getId()) {
                    other.server().unlink(serverPlayer, "washdown.status.unlinked");
                }
            }
        }
        this.drone.setPilotId(player.getId());
        this.lastPilotPacket = this.drone.tickCount;
        this.failsafeTicks = 0;
        this.away.reset();
        return true;
    }

    public void unlink(@Nullable ServerPlayer player, String messageKey) {
        if (this.drone.pilotId() == WashDrone.NO_PILOT) {
            return;
        }
        this.drone.setPilotId(WashDrone.NO_PILOT);
        this.drone.water().stopSpray();
        this.drone.forceTakeOver();
        this.away.reset();
        this.failsafeTicks = 0;
        if (player != null) {
            player.sendOverlayMessage(Component.translatable(messageKey));
        }
    }

    public Controls failsafeControls() {
        CopterSim sim = this.drone.sim();
        if (!sim.armed()) {
            return Controls.NEUTRAL;
        }
        if (sim.mode() != FlightMode.POSITION) {
            sim.setMode(FlightMode.POSITION);
        }
        this.failsafeTicks++;
        boolean landing = this.failsafeTicks > FAILSAFE_HOVER_TICKS || this.drone.battery() < FAILSAFE_LOW_BATTERY;
        return landing ? new Controls(0.0, 0.0, 0.0, descentThrottle(sim)) : Controls.HOLD;
    }

    public static double descentThrottle(CopterSim sim) {
        return NavController.THROTTLE_LOW * (1.0 - FAILSAFE_SINK / sim.spec().nav().maxSink());
    }

    public void charge(Player player, ItemStack stack) {
        if (this.drone.battery() >= 0.999F) {
            player.sendOverlayMessage(Component.translatable("washdown.status.battery_full"));
            return;
        }
        this.drone.setBattery(1.0F);
        this.drone.forceTakeOver();
        stack.consume(1, player);
        player.sendOverlayMessage(Component.translatable("washdown.status.charged"));
    }

    public boolean acceptPilotState(ServerPlayer player, DroneState state) {
        if (!state.finite()) {
            return false;
        }
        this.lastPilotPacket = this.drone.tickCount;
        Vec3 target = new Vec3(state.x(), state.y(), state.z());
        Vec3 current = this.drone.position();
        boolean bad = target.distanceTo(current) > MAX_STEP_PER_TICK;
        if (!bad) {
            AABB box = this.drone.getDimensions(this.drone.getPose()).makeBoundingBox(target).deflate(0.05);
            AABB now = this.drone.getBoundingBox().deflate(0.05);
            bad = !this.drone.level().noCollision(this.drone, box) && this.drone.level().noCollision(this.drone, now);
        }
        Quaterniond q = new Quaterniond(state.qx(), state.qy(), state.qz(), state.qw());
        if (q.lengthSquared() < 1.0e-4) {
            bad = true;
        }
        if (bad) {
            this.correct(player);
            return false;
        }
        this.drone.setPos(target);
        this.drone.setDeltaMovement(state.vx() * WashDrone.TICK, state.vy() * WashDrone.TICK, state.vz() * WashDrone.TICK);
        float battery = Math.min(state.battery(), this.drone.battery() + 1.0e-4F);
        this.drone.applyRemoteState(state.withBattery(battery), true);
        this.drone.setBattery(battery);
        return true;
    }

    private void correct(ServerPlayer player) {
        if (this.drone.tickCount - this.lastCorrection < CORRECTION_COOLDOWN) {
            return;
        }
        this.lastCorrection = this.drone.tickCount;
        Services.PLATFORM.sendToPlayer(player, new DroneStateS2C(this.drone.state(), true));
    }

    public void acceptReportedImpact(ServerLevel level, float deltaV) {
        if (this.drone.tickCount - this.lastReportedImpact < 10) {
            return;
        }
        this.lastReportedImpact = this.drone.tickCount;
        this.drone.applyImpact(level, (float) Math.min(deltaV, this.observedSpeed * 1.2 + 2.0));
    }

    public void skipHover() {
        this.failsafeTicks = Math.max(this.failsafeTicks, FAILSAFE_HOVER_TICKS + 1);
    }

    public int failsafeTicks() {
        return this.failsafeTicks;
    }

    public int awayTicks() {
        return this.away.ticks();
    }
}
