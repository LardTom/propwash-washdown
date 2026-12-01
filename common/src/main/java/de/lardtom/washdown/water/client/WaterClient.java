package de.lardtom.washdown.water.client;

import de.lardtom.washdown.client.DroneControl;
import de.lardtom.washdown.drone.WashDrone;
import de.lardtom.washdown.sim.water.LanceAngle;
import de.lardtom.washdown.sim.water.SprayStage;
import de.lardtom.washdown.water.PumpBlock;
import de.lardtom.washdown.water.WaterSwitches;
import de.lardtom.propwash.input.addon.client.AddonSwitchClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;

import java.util.Locale;

public final class WaterClient {
    public static final double AXIS_DEADBAND = 0.03;

    private static boolean hooked;
    private static boolean seen;
    private static int lastDrone = Integer.MIN_VALUE;
    private static SprayStage lastStage = SprayStage.OFF;
    private static boolean lastFoam;

    private WaterClient() {
    }

    public static synchronized void init() {
        if (hooked) {
            return;
        }
        hooked = true;
        PumpBlock.clientUse = pos -> Minecraft.getInstance().gui.setScreen(new PumpScreen(pos));
        WashDrone.menuOpener = drone -> Minecraft.getInstance().gui.setScreen(new DroneMenuScreen(drone));
    }

    public static void tick(Minecraft minecraft) {
        if (!hooked) {
            init();
        }
        pilot(minecraft);
        JetClient.tick(minecraft);
        WaterSounds.tick(minecraft);
    }

    private static void pilot(Minecraft minecraft) {
        LocalPlayer player = minecraft.player;
        WashDrone drone = player == null ? null : DroneControl.linked();
        if (player == null || drone == null) {
            seen = false;
            lastDrone = Integer.MIN_VALUE;
            return;
        }
        if (drone.getId() != lastDrone) {
            seen = false;
            lastDrone = drone.getId();
        }
        if (!drone.isLocalInstanceAuthoritative()) {
            return;
        }
        boolean spray = AddonSwitchClient.localActive(WaterSwitches.SPRAY);
        boolean high = AddonSwitchClient.localActive(WaterSwitches.SPRAY_HIGH);
        boolean foam = AddonSwitchClient.localActive(WaterSwitches.FOAM);
        double axis = AddonSwitchClient.localAxis(WaterSwitches.LANCE, 0.0);
        double lance = Math.abs(axis) > AXIS_DEADBAND ? LanceAngle.fromAxis(axis) : drone.water().presetAngle();
        SprayStage stage = SprayStage.of(spray, high);
        if (seen && stage != lastStage) {
            status(player, "washdown.water.status.stage." + stage.name().toLowerCase(Locale.ROOT));
            if (stage != SprayStage.OFF && !drone.water().connected()) {
                status(player, "washdown.water.status.no_hose");
            } else if (stage != SprayStage.OFF && drone.waterLeft() == 0.0F) {
                status(player, "washdown.water.status.tank_empty");
            }
        } else if (seen && foam != lastFoam) {
            status(player, foam ? "washdown.water.status.foam_on" : "washdown.water.status.foam_off");
        }
        drone.water().setPilotInput(stage, foam, lance);
        lastStage = stage;
        lastFoam = foam;
        seen = true;
    }

    private static void status(LocalPlayer player, String key) {
        player.sendOverlayMessage(Component.translatable(key));
    }
}
