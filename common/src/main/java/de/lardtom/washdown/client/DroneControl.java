package de.lardtom.washdown.client;

import de.lardtom.washdown.drone.WashDrone;
import de.lardtom.washdown.net.DroneCommandC2S;
import de.lardtom.washdown.net.DroneImpactC2S;
import de.lardtom.washdown.net.DroneStateC2S;
import de.lardtom.washdown.platform.ClientServices;
import de.lardtom.washdown.remote.FpvGoggles;
import de.lardtom.washdown.remote.RadioSwitches;
import de.lardtom.washdown.remote.RemoteServer;
import de.lardtom.washdown.sim.Controls;
import de.lardtom.washdown.sim.FlightMode;
import de.lardtom.washdown.sim.NavController;
import de.lardtom.propwash.input.RadioSource;
import de.lardtom.propwash.input.RadioState;
import de.lardtom.propwash.input.StickPositions;
import de.lardtom.propwash.input.SwitchFunction;
import de.lardtom.propwash.input.addon.client.AddonSwitchClient;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import org.jspecify.annotations.Nullable;

import java.util.Locale;

public final class DroneControl {
    public static final int USE_LATCH_TICKS = 10;
    private static final int DISARM_HOLD_TICKS = 10;
    private static final double KEY_STICK_RATE = 0.15;

    private static boolean hooked;
    private static int linkedId = Integer.MIN_VALUE;
    private static CameraView view = CameraView.EYES;
    private static boolean gogglesBefore;
    private static double yawStick;
    private static double pitchStick;
    private static double rollStick;
    private static int armHeld;
    private static boolean armLatch;
    private static boolean radioSeen;
    private static boolean radioArm;
    private static boolean radioAngle;
    private static boolean radioPosition;
    private static boolean sensorsSeen;
    private static boolean gpsForcedBefore;
    private static boolean gpsLostBefore;
    private static int stopSentFor = Integer.MIN_VALUE;
    private static int useLatch;
    private static @Nullable Controls override;
    private static @Nullable String notice;

    private DroneControl() {
    }

    private static void hook() {
        hooked = true;
        WashDrone.pilotInput = DroneControl::controls;
        WashDrone.localPlayerId = () -> {
            LocalPlayer player = Minecraft.getInstance().player;
            return player == null ? Integer.MIN_VALUE : player.getId();
        };
        WashDrone.impactSink = (drone, deltaV) -> ClientServices.PLATFORM.sendToServer(new DroneImpactC2S(drone.getId(), deltaV));
        RemoteServer.clientFlying = player -> {
            WashDrone drone = linked();
            return drone == null ? null : drone.getUUID();
        };
    }

    public static void preTick(Minecraft minecraft) {
        if (!hooked) {
            hook();
        }
        CoreKeys.resolve(minecraft);
        Options options = minecraft.options;
        if (useLatch > 0) {
            useLatch--;
            drain(options.keyUse);
        }
        if (minecraft.player == null || minecraft.level == null || minecraft.gui.screen() != null || linked() == null) {
            return;
        }
        boolean used = false;
        while (options.keyUse.consumeClick()) {
            used = true;
        }
        drain(options.keyUse);
        drain(options.keyAttack);
        drain(options.keyPickItem);
        drain(options.keyTogglePerspective);
        if (used) {
            requestStop();
        }
    }

    public static void requestStop() {
        WashDrone drone = linked();
        useLatch = USE_LATCH_TICKS;
        Minecraft.getInstance().options.keyUse.setDown(false);
        if (drone == null || stopSentFor == drone.getId()) {
            return;
        }
        stopSentFor = drone.getId();
        ClientServices.PLATFORM.sendToServer(new DroneCommandC2S(drone.getId(), DroneCommandC2S.UNLINK));
    }

    private static void drain(KeyMapping mapping) {
        while (mapping.consumeClick()) {
            mapping.setDown(false);
        }
        mapping.setDown(false);
    }

    public static void setOverride(@Nullable Controls controls) {
        override = controls;
    }

    public static @Nullable WashDrone linked() {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || minecraft.level == null) {
            return null;
        }
        if (minecraft.level.getEntity(linkedId) instanceof WashDrone drone && !drone.isRemoved() && drone.pilotId() == player.getId()) {
            return drone;
        }
        for (Entity entity : minecraft.level.entitiesForRendering()) {
            if (entity instanceof WashDrone drone && !drone.isRemoved() && drone.pilotId() == player.getId()) {
                linkedId = drone.getId();
                return drone;
            }
        }
        return null;
    }

    public static CameraView view() {
        return linked() == null ? CameraView.EYES : view;
    }

    public static void setView(CameraView value) {
        view = value;
    }

    public static boolean suppressMovement() {
        return hooked && linked() != null;
    }

    public static boolean controller() {
        RadioState radio = RadioState.INSTANCE;
        return radio.connected() && (radio.source() == RadioSource.JOYSTICK || radio.source() == RadioSource.GAMEPAD);
    }

    public static @Nullable String notice() {
        return notice;
    }

    public static void clientTick(Minecraft minecraft) {
        if (!hooked) {
            hook();
        }
        DroneSounds.tick(minecraft);
        LocalPlayer player = minecraft.player;
        if (player == null || minecraft.level == null) {
            reset();
            return;
        }
        CoreKeys.resolve(minecraft);
        WashDrone drone = linked();
        if (drone == null) {
            if (linkedId != Integer.MIN_VALUE) {
                reset();
            }
            stopSentFor = Integer.MIN_VALUE;
            drainKeys();
            return;
        }
        if (linkedId != drone.getId()) {
            reset();
            linkedId = drone.getId();
            CoreKeys.drainAll();
        }
        if (CoreKeys.EXIT.presses() > 0) {
            requestStop();
            return;
        }
        switchView(player);
        handleSwitches(player, drone);
        handleSensors(player, drone);
        handleGps(player, drone);
        if (drone.isLocalInstanceAuthoritative()) {
            ClientServices.PLATFORM.sendToServer(new DroneStateC2S(drone.state()));
        }
    }

    private static void switchView(LocalPlayer player) {
        boolean goggles = FpvGoggles.worn(player);
        int presses = WashdownKeys.clicks(WashdownKeys.CAMERA);
        CameraView before = view;
        view = ViewSwitch.next(goggles, gogglesBefore, view, false);
        gogglesBefore = goggles;
        for (int i = 0; i < presses; i++) {
            view = ViewSwitch.next(goggles, gogglesBefore, view, true);
        }
        if (ViewSwitch.needsGoggles(goggles, presses > 0)) {
            status(player, "washdown.view.need_goggles");
        } else if (view != before) {
            status(player, "washdown.view." + view.name().toLowerCase(Locale.ROOT));
        }
    }

    private static void handleSwitches(LocalPlayer player, WashDrone drone) {
        boolean authoritative = drone.isLocalInstanceAuthoritative();
        if (controller()) {
            RadioState radio = RadioState.INSTANCE;
            boolean arm = radio.isActive(SwitchFunction.ARM);
            boolean angle = radio.isActive(SwitchFunction.ANGLE);
            boolean position = radio.isActive(SwitchFunction.POS_HOLD);
            if (radioSeen && authoritative) {
                if (arm != radioArm) {
                    if (arm) {
                        tryArm(player, drone);
                    } else if (drone.sim().armed()) {
                        drone.sim().disarm();
                        status(player, "washdown.status.disarmed");
                    }
                }
                if (position != radioPosition) {
                    setMode(player, drone, position ? FlightMode.POSITION : FlightMode.ATTITUDE);
                } else if (angle != radioAngle) {
                    setMode(player, drone, angle ? FlightMode.ATTITUDE : FlightMode.POSITION);
                }
            }
            radioArm = arm;
            radioAngle = angle;
            radioPosition = position;
            radioSeen = true;
        }
        boolean down = CoreKeys.ARM.down();
        if (CoreKeys.ARM.presses() > 0 && authoritative && !drone.sim().armed() && !armLatch) {
            tryArm(player, drone);
            armLatch = true;
        }
        if (down && authoritative && drone.sim().armed() && !armLatch) {
            if (++armHeld >= DISARM_HOLD_TICKS) {
                drone.sim().disarm();
                status(player, "washdown.status.disarmed");
                armLatch = true;
            }
        } else if (!down) {
            armHeld = 0;
            armLatch = false;
        }
        for (int i = CoreKeys.MODE.presses(); i > 0; i--) {
            if (authoritative) {
                setMode(player, drone, drone.sim().mode().next());
            }
        }
    }

    private static void setMode(LocalPlayer player, WashDrone drone, FlightMode mode) {
        if (!drone.sim().setMode(mode)) {
            status(player, "washdown.status.gps_not_ready");
            return;
        }
        status(player, mode == FlightMode.POSITION ? "washdown.status.position" : "washdown.status.attitude");
    }

    private static void handleSensors(LocalPlayer player, WashDrone drone) {
        if (!drone.isLocalInstanceAuthoritative()) {
            return;
        }
        boolean enabled = !AddonSwitchClient.localActive(RadioSwitches.SENSORS_OFF);
        if (enabled != drone.sim().sensorsEnabled()) {
            drone.setSensorState(enabled);
            if (sensorsSeen) {
                status(player, enabled ? "washdown.status.sensors_on" : "washdown.status.sensors_off");
            }
        }
        sensorsSeen = true;
    }

    private static void handleGps(LocalPlayer player, WashDrone drone) {
        if (!drone.isLocalInstanceAuthoritative()) {
            return;
        }
        boolean forced = drone.sim().gpsForcedAttitude();
        boolean lost = drone.sim().gps().lost();
        if (forced && !gpsForcedBefore) {
            status(player, "washdown.status.gps_lost");
        } else if (forced && gpsLostBefore && !lost) {
            status(player, "washdown.status.gps_back");
        }
        gpsForcedBefore = forced;
        gpsLostBefore = lost;
    }

    private static void tryArm(LocalPlayer player, WashDrone drone) {
        double current = controller() ? RadioState.INSTANCE.sticks().throttle() : keyThrottlePosition();
        boolean safe = current <= NavController.THROTTLE_HIGH;
        if (drone.sim().arm(safe)) {
            status(player, drone.sim().mode() == FlightMode.POSITION ? "washdown.status.armed_position" : "washdown.status.armed_attitude");
        } else {
            status(player, !safe ? "washdown.status.throttle_high" : "washdown.status.battery_empty");
        }
    }

    private static void status(LocalPlayer player, String key) {
        notice = key;
        player.sendOverlayMessage(Component.translatable(key));
    }

    private static double keyThrottlePosition() {
        return 0.5 + (CoreKeys.THROTTLE_UP.down() ? 0.5 : 0.0) - (CoreKeys.THROTTLE_DOWN.down() ? 0.5 : 0.0);
    }

    private static double axis(CoreKeys.Key positive, CoreKeys.Key negative) {
        return (positive.down() ? 1.0 : 0.0) - (negative.down() ? 1.0 : 0.0);
    }

    private static Controls controls(WashDrone drone) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || drone.pilotId() != player.getId()) {
            return Controls.HOLD;
        }
        Controls forced = override;
        if (forced != null) {
            return forced;
        }
        if (controller()) {
            StickPositions sticks = RadioState.INSTANCE.sticks();
            return new Controls(sticks.roll(), sticks.pitch(), sticks.yaw(), sticks.throttle());
        }
        boolean screen = minecraft.gui.screen() != null;
        double pitchTarget = screen ? 0.0 : axis(CoreKeys.PITCH_FORWARD, CoreKeys.PITCH_BACK);
        double rollTarget = screen ? 0.0 : axis(CoreKeys.ROLL_RIGHT, CoreKeys.ROLL_LEFT);
        double yawTarget = screen ? 0.0 : axis(CoreKeys.YAW_RIGHT, CoreKeys.YAW_LEFT);
        pitchStick += Mth.clamp(pitchTarget - pitchStick, -KEY_STICK_RATE, KEY_STICK_RATE);
        rollStick += Mth.clamp(rollTarget - rollStick, -KEY_STICK_RATE, KEY_STICK_RATE);
        yawStick += (yawTarget - yawStick) * 0.4;
        double t = screen ? 0.5 : keyThrottlePosition();
        return new Controls(rollStick, pitchStick, yawStick, t);
    }

    private static void drainKeys() {
        WashdownKeys.clicks(WashdownKeys.CAMERA);
    }

    private static void reset() {
        linkedId = Integer.MIN_VALUE;
        view = CameraView.EYES;
        gogglesBefore = false;
        sensorsSeen = false;
        gpsForcedBefore = false;
        gpsLostBefore = false;
        yawStick = 0.0;
        pitchStick = 0.0;
        rollStick = 0.0;
        armHeld = 0;
        armLatch = false;
        radioSeen = false;
        notice = null;
    }
}
