package de.lardtom.washdown.water;

import de.lardtom.washdown.drone.WashDrone;
import de.lardtom.washdown.rules.WashdownRules;
import de.lardtom.washdown.sim.water.LanceAngle;
import de.lardtom.washdown.sim.water.Nozzle;
import de.lardtom.washdown.water.net.CleanHitsC2S;
import de.lardtom.washdown.water.net.DroneMenuC2S;
import de.lardtom.washdown.water.net.PumpActionC2S;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Locale;

public final class WaterServer {
    public static final double MENU_REACH = 8.0;
    public static final double CONNECT_SLACK = 1.0;

    private WaterServer() {
    }

    private static @Nullable WashDrone drone(ServerPlayer player, int entityId) {
        Entity entity = player.level().getEntity(entityId);
        return entity instanceof WashDrone drone && !drone.isRemoved() ? drone : null;
    }

    public static int onHits(ServerPlayer player, CleanHitsC2S payload) {
        WashDrone drone = drone(player, payload.entityId());
        if (drone == null || drone.pilotId() != player.getId() || !(player.level() instanceof ServerLevel level)) {
            return 0;
        }
        return drone.water().acceptHits(level, player, payload.hits());
    }

    public static void onDroneMenu(ServerPlayer player, DroneMenuC2S payload) {
        WashDrone drone = drone(player, payload.entityId());
        if (drone == null || !(player.level() instanceof ServerLevel level) || player.isSpectator()) {
            return;
        }
        String denied = denial(player, drone);
        if (denied != null) {
            player.sendOverlayMessage(Component.translatable(denied));
            return;
        }
        int bits = drone.nozzleBits();
        switch (payload.action()) {
            case DroneMenuC2S.NOZZLE -> drone.setNozzleBits(DroneWater.bits(Nozzle.byId(payload.value()), bits >> 2 & 3));
            case DroneMenuC2S.ANGLE -> {
                int preset = Math.max(0, Math.min(LanceAngle.PRESETS.length - 1, payload.value()));
                drone.setNozzleBits(DroneWater.bits(Nozzle.byId(bits & 3), preset));
            }
            case DroneMenuC2S.DISCONNECT -> drone.water().disconnect(level, null);
            case DroneMenuC2S.PICK_UP -> {
                if (!drone.pickUp(player)) {
                    player.sendOverlayMessage(Component.translatable("washdown.water.menu.pick_up_denied"));
                }
            }
            default -> {
            }
        }
    }

    public static void onPumpAction(ServerPlayer player, PumpActionC2S payload) {
        if (!(player.level() instanceof ServerLevel level) || player.isSpectator()) {
            return;
        }
        BlockPos pos = payload.pos();
        if (!level.isLoaded(pos) || player.distanceToSqr(Vec3.atCenterOf(pos)) > PumpBlockEntity.REACH * PumpBlockEntity.REACH
                || !(level.getBlockEntity(pos) instanceof PumpBlockEntity pump)) {
            return;
        }
        switch (payload.action()) {
            case PumpActionC2S.PRESSURE -> pump.setPressure(payload.value());
            case PumpActionC2S.REFILL -> {
                if (!pump.refill(level.getGameTime())) {
                    player.sendOverlayMessage(Component.translatable("washdown.water.pump.refill_wait"));
                    return;
                }
                player.sendOverlayMessage(Component.translatable(pump.unlimited() ? "washdown.water.pump.unlimited_hint" : "washdown.water.pump.refilled",
                        pump.limit()));
            }
            case PumpActionC2S.CONNECT -> connect(player, level, pos, pump, payload.value());
            case PumpActionC2S.DISCONNECT -> disconnect(player, level, pos);
            default -> {
            }
        }
    }

    public static @Nullable String denial(ServerPlayer player, WashDrone drone) {
        boolean pilot = drone.pilotId() == player.getId();
        if (drone.pilotId() != WashDrone.NO_PILOT && !pilot) {
            return "washdown.status.busy";
        }
        if (!pilot && player.distanceTo(drone) > MENU_REACH) {
            return "washdown.water.status.drone_too_far";
        }
        return null;
    }

    public static int disconnect(ServerPlayer player, ServerLevel level, BlockPos pos) {
        int done = 0;
        String denied = null;
        for (WashDrone drone : connectedTo(level, pos)) {
            String reason = denial(player, drone);
            if (reason != null) {
                denied = reason;
                continue;
            }
            drone.water().disconnect(level, "washdown.water.status.disconnected");
            done++;
        }
        player.sendOverlayMessage(Component.translatable(done == 0 && denied != null ? denied : "washdown.water.pump.disconnected"));
        return done;
    }

    public static boolean connect(ServerPlayer player, ServerLevel level, BlockPos pos, PumpBlockEntity pump, int droneId) {
        Entity entity = level.getEntity(droneId);
        if (!(entity instanceof WashDrone drone) || drone.isRemoved()) {
            return false;
        }
        String denied = denial(player, drone);
        if (denied != null) {
            player.sendOverlayMessage(Component.translatable(denied));
            return false;
        }
        double length = WashdownRules.hoseLength(level);
        Vec3 outlet = pump.outlet();
        Vector3d port = drone.water().portWorld(new Vector3d());
        double distance = outlet.distanceTo(new Vec3(port.x, port.y, port.z));
        if (distance > length - CONNECT_SLACK) {
            player.sendOverlayMessage(Component.translatable("washdown.water.pump.too_far", String.format(Locale.ROOT, "%.0f", distance),
                    (int) length));
            return false;
        }
        for (WashDrone other : connectedTo(level, pos)) {
            if (other != drone) {
                String reason = denial(player, other);
                if (reason != null) {
                    player.sendOverlayMessage(Component.translatable("washdown.water.pump.in_use"));
                    return false;
                }
            }
        }
        for (WashDrone other : connectedTo(level, pos)) {
            if (other != drone) {
                other.water().disconnect(level, "washdown.water.status.disconnected");
            }
        }
        drone.water().connect(pos, pump);
        player.sendOverlayMessage(Component.translatable("washdown.water.pump.connected", drone.label()));
        return true;
    }

    public static List<WashDrone> connectedTo(ServerLevel level, BlockPos pos) {
        double reach = WashdownRules.HOSE_LENGTH_MAX + DroneWater.TEAR_MARGIN + 2.0;
        return level.getEntitiesOfClass(WashDrone.class, new AABB(pos).inflate(reach),
                drone -> drone.pumpPos().map(pos::equals).orElse(false));
    }
}
