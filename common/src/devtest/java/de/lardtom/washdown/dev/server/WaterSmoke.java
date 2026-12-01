package de.lardtom.washdown.dev.server;

import com.mojang.authlib.GameProfile;
import de.lardtom.washdown.Washdown;
import de.lardtom.washdown.drone.WashDrone;
import de.lardtom.washdown.platform.Services;
import de.lardtom.washdown.registry.WashdownEntities;
import de.lardtom.washdown.rules.WashdownRules;
import de.lardtom.washdown.sim.FlightMode;
import de.lardtom.washdown.sim.water.SprayMode;
import de.lardtom.washdown.sim.water.SprayStage;
import de.lardtom.washdown.sim.water.WaterPhysics;
import de.lardtom.washdown.water.Cleaning;
import de.lardtom.washdown.water.CleaningSink;
import de.lardtom.washdown.water.JetHit;
import de.lardtom.washdown.water.PumpBlock;
import de.lardtom.washdown.water.PumpBlockEntity;
import de.lardtom.washdown.water.WaterRegistry;
import de.lardtom.washdown.water.WaterServer;
import de.lardtom.washdown.water.net.CleanHitsC2S;
import de.lardtom.washdown.water.net.DroneMenuC2S;
import de.lardtom.washdown.water.net.PumpActionC2S;
import de.lardtom.propwash.server.AddonWorldRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.gamerules.GameRule;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Consumer;

final class WaterSmoke {
    static final int LIMIT_LITERS = 2;
    static final int SPRAY_CHECK = 40;
    static final int EMPTY_CHECK = 250;
    static final int DONE = 270;

    private final Consumer<String> line;
    private final Consumer<String> fail;
    private BlockPos pump = BlockPos.ZERO;
    private int droneId = -1;
    private ServerPlayer near;
    private ServerPlayer atPump;
    private ServerPlayer far;
    private int startedAt = -1;
    private boolean done;
    private int accepted;
    private Vec3 start = Vec3.ZERO;

    WaterSmoke(Consumer<String> line, Consumer<String> fail) {
        this.line = line;
        this.fail = fail;
    }

    boolean done() {
        return this.done;
    }

    @SuppressWarnings("unchecked")
    private static void setLimit(MinecraftServer server, int liters) {
        GameRule<Integer> rule = (GameRule<Integer>) AddonWorldRules.gameRule(Washdown.id(WashdownRules.WATER_LIMIT)).orElseThrow();
        server.getGameRules().set(rule, liters, server);
    }

    private WashDrone drone(ServerLevel level) {
        return level.getEntity(this.droneId) instanceof WashDrone drone && !drone.isRemoved() ? drone : null;
    }

    void place(ServerLevel level, BlockPos column, int tick) {
        BlockPos corner = new BlockPos((column.getX() >> 4 << 4) + 2, 0, (column.getZ() >> 4 << 4) + 8);
        int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, corner.getX(), corner.getZ());
        this.pump = corner.atY(top);
        level.setBlock(this.pump, WaterRegistry.pump().defaultBlockState().setValue(PumpBlock.FACING, Direction.WEST), 3);
        setLimit(level.getServer(), LIMIT_LITERS);
        if (!(level.getBlockEntity(this.pump) instanceof PumpBlockEntity be)) {
            this.fail.accept("Pumpe ohne Block-Entity");
            this.done = true;
            return;
        }
        WashDrone drone = WashdownEntities.wd4().create(level, EntitySpawnReason.COMMAND);
        if (drone == null) {
            throw new IllegalStateException("WD-4 nicht erzeugt");
        }
        drone.snapTo(this.pump.getX() + 10.5, top, this.pump.getZ() + 0.5, 0.0F, 0.0F);
        drone.initFromItem(0.0F, 1.0F);
        drone.setArmedState(false);
        drone.setModeState(FlightMode.POSITION);
        level.addFreshEntity(drone);
        this.droneId = drone.getId();
        this.atPump = Services.PLATFORM.fakePlayer(level, new GameProfile(UUID.fromString("00000000-0000-0000-0000-00000000002a"), "SmokeAtPump"));
        this.near = Services.PLATFORM.fakePlayer(level, new GameProfile(UUID.fromString("00000000-0000-0000-0000-00000000002b"), "SmokeNear"));
        this.far = Services.PLATFORM.fakePlayer(level, new GameProfile(UUID.fromString("00000000-0000-0000-0000-00000000002c"), "SmokeFar"));
        this.atPump.snapTo(this.pump.getX() - 1.0, top, this.pump.getZ() + 0.5, 0.0F, 0.0F);
        this.near.snapTo(this.pump.getX() + 5.5, top, this.pump.getZ() + 2.0, 0.0F, 0.0F);
        this.far.snapTo(this.pump.getX() - 40.0, top, this.pump.getZ() + 0.5, 0.0F, 0.0F);
        WaterServer.onPumpAction(this.far, new PumpActionC2S(this.pump, PumpActionC2S.CONNECT, drone.getId()));
        boolean farRejected = drone.pumpPos().isEmpty();
        WaterServer.onPumpAction(this.atPump, new PumpActionC2S(this.pump, PumpActionC2S.CONNECT, drone.getId()));
        boolean pumpOnlyRejected = drone.pumpPos().isEmpty();
        WaterServer.onDroneMenu(this.far, new DroneMenuC2S(drone.getId(), DroneMenuC2S.PICK_UP, 0));
        boolean pickRejected = !drone.isRemoved();
        WaterServer.onPumpAction(this.near, new PumpActionC2S(this.pump, PumpActionC2S.CONNECT, drone.getId()));
        boolean connected = drone.pumpPos().map(this.pump::equals).orElse(false);
        String state = String.format(Locale.ROOT,
                "Pumpe bei %s (Tank %.1f/%d l, %d bar), WD-4 10 m daneben: ferner Spieler abgewiesen %s, Spieler nur an der Pumpe abgewiesen %s, "
                        + "fernes Einpacken abgewiesen %s, Spieler zwischen Pumpe und Drohne schließt an %s",
                this.pump.toShortString(), be.water(), be.limit(), be.pressure(), farRejected, pumpOnlyRejected, pickRejected, connected);
        if (!farRejected || !pumpOnlyRejected || !pickRejected || !connected || be.limit() != LIMIT_LITERS || Math.abs(be.water() - LIMIT_LITERS) > 1.0e-6) {
            this.fail.accept(state);
            this.done = true;
            return;
        }
        this.line.accept(state);
        drone.water().setPilotInput(SprayStage.NORMAL, false, 0.0);
        this.start = drone.position();
        this.startedAt = tick;
    }

    void tick(ServerLevel level, int tick) {
        if (this.done || this.startedAt < 0) {
            return;
        }
        int t = tick - this.startedAt;
        WashDrone drone = this.drone(level);
        if (drone == null) {
            this.fail.accept("Wasser-Drohne verschwunden");
            this.done = true;
            return;
        }
        PumpBlockEntity be = level.getBlockEntity(this.pump) instanceof PumpBlockEntity p ? p : null;
        if (be == null) {
            this.fail.accept("Pumpe verschwunden");
            this.done = true;
            return;
        }
        if (t == SPRAY_CHECK) {
            this.spraying(level, drone, be);
        } else if (t == EMPTY_CHECK) {
            this.empty(level, drone, be);
        } else if (t >= DONE) {
            this.finish(level, drone, be);
        }
    }

    private void spraying(ServerLevel level, WashDrone drone, PumpBlockEntity be) {
        double bar = drone.water().valve().bar();
        double flow = drone.water().valve().flow();
        boolean hoseOk = drone.water().attached() && drone.water().hose().nodes() > 2;
        double lowest = Double.POSITIVE_INFINITY;
        for (int i = 0; i < drone.water().hose().nodes(); i++) {
            lowest = Math.min(lowest, drone.water().hose().y(i));
        }
        Vector3d nozzle = drone.water().nozzleWorld(new Vector3d());
        BlockPos wall = BlockPos.containing(nozzle.x, nozzle.y, this.pump.getZ() - 4);
        Vec3 point = new Vec3(nozzle.x, nozzle.y, wall.getZ() + 1.0);
        List<JetHit> hits = new ArrayList<>();
        hits.add(new JetHit(wall, Direction.SOUTH, point, 0.2, 0.004, 60.0, 0.95, false));
        hits.add(new JetHit(wall.offset(0, 0, -14), Direction.SOUTH, point.add(0, 0, -14), 0.2, 0.004, 60.0, 0.95, false));
        hits.add(new JetHit(wall, Direction.SOUTH, new Vec3(Double.NaN, point.y, point.z), 0.2, 0.004, 60.0, 0.95, false));
        hits.add(new JetHit(wall, Direction.SOUTH, point, 0.2, 0.004, 999.0, 0.95, false));
        hits.add(new JetHit(wall, Direction.SOUTH, point, 2.0, 0.004, 60.0, 0.95, false));
        CleaningSink before = Cleaning.sink;
        int[] counted = {0};
        Cleaning.sink = (lvl, pilot, list) -> counted[0] += list.size();
        int byStranger;
        int byPilot;
        try {
            byStranger = WaterServer.onHits(this.near, new CleanHitsC2S(drone.getId(), hits));
            drone.setPilotId(this.near.getId());
            try {
                byPilot = WaterServer.onHits(this.near, new CleanHitsC2S(drone.getId(), hits));
            } finally {
                drone.setPilotId(WashDrone.NO_PILOT);
            }
        } finally {
            Cleaning.sink = before;
        }
        this.accepted = counted[0];
        String state = String.format(Locale.ROOT,
                "Sprühen NORMAL nach %d Ticks: %.0f bar, %.1f l/min, Tank %.2f l, Schlauch %d Glieder (tiefstes %.2f m über der Pumpe), Treffer: "
                        + "Fremder %d, Pilot %d von %d (12 m, NaN, Druck, Radius verworfen), Senke %d",
                SPRAY_CHECK, bar, flow, be.water(), drone.water().hose().nodes(), lowest - this.pump.getY(), byStranger, byPilot, hits.size(),
                this.accepted);
        WaterPhysics.Flow expected = WaterPhysics.solve(SprayMode.RINSE, be.pressure(), drone.water().height(), WashdownRules.hoseLength(level));
        state += String.format(Locale.ROOT, ", erwartet %.0f bar und %.1f l/min bei %d bar Pumpendruck", expected.bar(), expected.litersPerMinute(), be.pressure());
        if (bar < expected.bar() * 0.95 || flow < expected.litersPerMinute() * 0.95 || expected.bar() < 60.0 || be.water() > LIMIT_LITERS - 0.25 || !hoseOk
                || byStranger != 0 || byPilot != 1 || this.accepted != 1) {
            this.fail.accept(state);
        } else {
            this.line.accept(state);
        }
    }

    private void empty(ServerLevel level, WashDrone drone, PumpBlockEntity be) {
        double bar = drone.water().valve().bar();
        boolean recent = drone.water().sprayedRecently();
        double moved = drone.position().distanceTo(this.start);
        String state = String.format(Locale.ROOT, "Wasserlimit %d l nach %d Ticks: Tank %.3f l, verbraucht %.2f l, Düse %.1f bar, H2O-Anzeige %.1f, sprüht %s, "
                        + "Drohne am Boden durch Rückstoß %.2f m verschoben",
                LIMIT_LITERS, EMPTY_CHECK, be.water(), be.used(), bar, drone.waterLeft(), recent, moved);
        if (!be.empty() || bar > 0.5 || drone.waterLeft() != 0.0F || Math.abs(be.used() - LIMIT_LITERS) > 0.05 || recent || moved > 0.5) {
            this.fail.accept(state);
        } else {
            this.line.accept(state);
        }
    }

    private void finish(ServerLevel level, WashDrone drone, PumpBlockEntity be) {
        int pressure = be.pressure();
        WaterServer.onPumpAction(this.far, new PumpActionC2S(this.pump, PumpActionC2S.PRESSURE, WaterPhysics.PUMP_MIN));
        WaterServer.onPumpAction(this.far, new PumpActionC2S(this.pump, PumpActionC2S.REFILL, 0));
        boolean farIgnored = be.pressure() == pressure && be.water() == 0.0;
        WaterServer.onPumpAction(this.atPump, new PumpActionC2S(this.pump, PumpActionC2S.PRESSURE, 9999));
        int clamped = be.pressure();
        WaterServer.onPumpAction(this.atPump, new PumpActionC2S(this.pump, PumpActionC2S.PRESSURE, pressure));
        WaterServer.onPumpAction(this.near, new PumpActionC2S(this.pump, PumpActionC2S.REFILL, 0));
        double refilled = be.water();
        be.draw(0.5);
        WaterServer.onPumpAction(this.near, new PumpActionC2S(this.pump, PumpActionC2S.REFILL, 0));
        boolean throttled = Math.abs(be.water() - (LIMIT_LITERS - 0.5)) < 1.0e-6;
        WaterServer.onDroneMenu(this.far, new DroneMenuC2S(drone.getId(), DroneMenuC2S.DISCONNECT, 0));
        boolean farKept = drone.pumpPos().isPresent();
        WaterServer.onPumpAction(this.atPump, new PumpActionC2S(this.pump, PumpActionC2S.DISCONNECT, 0));
        boolean pumpOnlyKept = drone.pumpPos().isPresent();
        WaterServer.onDroneMenu(this.near, new DroneMenuC2S(drone.getId(), DroneMenuC2S.DISCONNECT, 0));
        boolean detached = drone.pumpPos().isEmpty();
        setLimit(level.getServer(), 0);
        String state = String.format(Locale.ROOT, "Pumpe: ferner Spieler darf Druck und Auffüllen nicht %s, Druck 9999 geklemmt auf %d bar, Auffüllen %.1f l, "
                        + "zweites Auffüllen im selben Tick abgewiesen %s; Lösen: ferner Spieler abgewiesen %s, Spieler nur an der Pumpe abgewiesen %s, "
                        + "über das Drohnenmenü gelöst %s",
                farIgnored, clamped, refilled, throttled, farKept, pumpOnlyKept, detached);
        if (!farIgnored || clamped != WaterPhysics.PUMP_MAX || Math.abs(refilled - LIMIT_LITERS) > 1.0e-6 || !throttled || !farKept || !pumpOnlyKept
                || !detached) {
            this.fail.accept(state);
        } else {
            this.line.accept(state);
        }
        drone.water().stopSpray();
        drone.discard();
        this.done = true;
    }
}
