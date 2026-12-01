package de.lardtom.washdown.client.hud;

import de.lardtom.washdown.Washdown;
import de.lardtom.washdown.client.DroneControl;
import de.lardtom.washdown.client.config.ClientSettings;
import de.lardtom.washdown.client.osd.OsdPart;
import de.lardtom.washdown.dirt.client.LookReadout;
import de.lardtom.washdown.drone.WashDrone;
import de.lardtom.washdown.job.client.JobHud;
import de.lardtom.washdown.sim.CopterSim;
import de.lardtom.washdown.sim.Gps;
import de.lardtom.washdown.sim.Clearance;
import de.lardtom.washdown.sim.ObstacleSide;
import de.lardtom.washdown.sim.sense.SensorCone;
import de.lardtom.washdown.water.client.WaterHud;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class DroneHud {
    public static final Identifier ID = Washdown.id("drone_hud");

    private static final int YELLOW = 0xFFFFBB00;
    private static final int WHITE = 0xFFFFFFFF;
    private static final int GREEN = 0xFF4CD964;
    private static final int RED = 0xFFFF453A;
    private static final int GREY = 0xFFB0B4BA;
    private static final HudLayout.Box[] BOXES = HudLayout.boxes();

    private DroneHud() {
    }

    public static void render(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.gui.hud.isHidden()) {
            return;
        }
        WashDrone drone = DroneControl.linked();
        HudFrame frame = drone == null ? HudFrame.foot(LookReadout.lines()) : frame(drone);
        HudLayout.render(graphics, minecraft.font, frame, ClientSettings.get(), graphics.guiWidth(), graphics.guiHeight(), BOXES);
    }

    public static HudLayout.Box box(OsdPart part) {
        return BOXES[part.ordinal()];
    }

    static HudFrame frame(WashDrone drone) {
        double vx = (drone.getX() - drone.xo) * 20.0;
        double vy = (drone.getY() - drone.yo) * 20.0;
        double vz = (drone.getZ() - drone.zo) * 20.0;
        double speed = Math.sqrt(vx * vx + vz * vz) * 3.6;
        boolean agl = drone.groundDistance() < WashDrone.GROUND_PROBE - 1.0;
        String climb = String.format(Locale.ROOT, "%s%.1f", vy >= 0.0 ? "+" : "", vy);
        float level = drone.battery();
        double power = drone.powerAverage();
        String rest = "--:--";
        if (drone.armed() && power > 500.0) {
            double seconds = level * drone.sim().spec().batteryJoules() / power;
            rest = String.format(Locale.ROOT, "%d:%02d", (int) (seconds / 60.0), (int) (seconds % 60.0));
        }
        HudFrame.Flight flight = new HudFrame.Flight(String.format(Locale.ROOT, "%.0f", speed),
                String.format(Locale.ROOT, "%.1f m", agl ? drone.groundDistance() : drone.getY()),
                Component.translatable(agl ? "washdown.hud.agl" : "washdown.hud.alt"), climb, vy < -4.0 ? RED : WHITE, level,
                String.format(Locale.ROOT, "%.0f%%", level * 100.0F), Component.translatable("washdown.hud.remaining", rest));
        CopterSim sim = drone.sim();
        boolean local = drone.isLocalInstanceAuthoritative();
        int sats = local ? sim.gps().satellites() : drone.gpsLost() ? 0 : Gps.SATS_MAX;
        boolean lost = local ? sim.gps().lost() : drone.gpsLost();
        int gpsColor = lost ? RED : sats < Gps.SATS_WEAK ? YELLOW : GREEN;
        List<HudFrame.Text> chips = List.of(
                new HudFrame.Text(Component.literal(drone.armed() ? "ARMED" : "DISARMED"), drone.armed() ? RED : GREEN),
                new HudFrame.Text(Component.literal("MODE " + drone.mode().osd()), YELLOW),
                new HudFrame.Text(Component.literal("GPS " + sats), gpsColor),
                new HudFrame.Text(Component.translatable("washdown.hud.view." + DroneControl.view().name().toLowerCase(Locale.ROOT)), GREY));
        Clearance clear = local ? sim.clearance() : Clearance.NONE;
        ObstacleSide nearest = ObstacleSide.FRONT;
        for (ObstacleSide side : ObstacleSide.values()) {
            if (clear.get(side) < clear.get(nearest)) {
                nearest = side;
            }
        }
        double range = clear.get(nearest);
        HudFrame.Text dist = null;
        if (drone.sensorsEnabled() && range < SensorCone.RANGE) {
            dist = new HudFrame.Text(Component.literal(String.format(Locale.ROOT, "DIST %s %.1fm", nearest.osd(), range)), range < 3.5 ? YELLOW : WHITE);
        }
        WaterHud.Line water = WaterHud.line(drone);
        JobHud.Line job = JobHud.line();
        return new HudFrame(chips, flight, dist, new HudFrame.Text(Component.literal(water.text()), water.color()),
                job == null ? null : new HudFrame.Text(Component.literal(job.text()), job.color()), JobHud.countdownDigit(), warnings(drone, local),
                LookReadout.lines(), true);
    }

    private static List<HudFrame.Text> warnings(WashDrone drone, boolean local) {
        List<HudFrame.Text> out = new ArrayList<>();
        CopterSim sim = drone.sim();
        if (local ? sim.gps().lost() : drone.gpsLost()) {
            out.add(new HudFrame.Text(Component.literal("GPS LOST - A MODE"), RED));
        } else if (local && sim.gpsForcedAttitude()) {
            out.add(new HudFrame.Text(Component.literal("GPS OK - P READY"), YELLOW));
        } else if (local && sim.gps().weak()) {
            out.add(new HudFrame.Text(Component.literal("GPS WEAK"), YELLOW));
        }
        if (!drone.sensorsEnabled()) {
            out.add(new HudFrame.Text(Component.literal("SENSORS OFF"), GREY));
        } else if (local && sim.obstacleBraking() && sim.nav().brakeSide() != null) {
            out.add(new HudFrame.Text(Component.literal("BRAKE " + sim.nav().brakeSide().osd()), YELLOW));
        }
        if (local && sim.tiltLimited()) {
            out.add(new HudFrame.Text(Component.literal("TILT LIMIT"), RED));
        }
        if (local && sim.wallShare() > 0.0) {
            out.add(new HudFrame.Text(Component.literal("WALL"), RED));
        }
        if (drone.battery() < 0.2F) {
            out.add(new HudFrame.Text(Component.translatable("washdown.hud.battery_low"), RED));
        }
        if (local && sim.vortex() > 0.08) {
            out.add(new HudFrame.Text(Component.translatable("washdown.hud.vortex"), RED));
        }
        for (WaterHud.Line line : WaterHud.warnings(drone)) {
            out.add(new HudFrame.Text(Component.literal(line.text()), line.color()));
        }
        return out;
    }
}
