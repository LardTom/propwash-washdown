package de.lardtom.washdown.job;

import de.lardtom.washdown.Washdown;
import de.lardtom.washdown.dirt.CleaningSpeed;
import de.lardtom.washdown.dirt.DirtStore;
import de.lardtom.washdown.dirt.LevelSurface;
import de.lardtom.washdown.drone.DroneServer;
import de.lardtom.washdown.drone.WashDrone;
import de.lardtom.washdown.job.net.JobActionC2S;
import de.lardtom.washdown.job.net.JobDataS2C;
import de.lardtom.washdown.job.net.JobHudS2C;
import de.lardtom.washdown.platform.Services;
import de.lardtom.washdown.rules.WashdownRules;
import de.lardtom.washdown.sim.FlightMode;
import de.lardtom.washdown.sim.water.SprayStage;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiPredicate;

public final class JobServer {
    public static final int COUNTDOWN_TICKS = 60;
    public static final int WAIT_TICKS = 60 * 20;
    public static final int HUD_INTERVAL = 5;
    public static final int COVER_INTERVAL = 20;
    public static final int COVER_MIN_INTERVAL = 5;
    public static final double REACH = 64.0;
    public static final double PILOT_SEARCH = 96.0;
    public static final double JET_RANGE = 12.0;
    public static final double CONTACT_MARGIN = 0.05;
    public static final double CONTACT_FLOOR = 0.15;
    public static final double NOZZLE_PROBE = 0.04;
    public static final double NOZZLE_GROUND = 0.3;

    public enum End {
        TARGET,
        TIME_LIMIT,
        STOPPED,
        PILOT_GONE,
        DRONE_LOST,
        DELETED;

        public String id() {
            return this.name().toLowerCase(Locale.ROOT);
        }
    }

    public record Outcome(boolean ok, Component message) {
        static Outcome ok(String key, Object... args) {
            return new Outcome(true, Component.translatable(key, args));
        }

        static Outcome fail(String key, Object... args) {
            return new Outcome(false, Component.translatable(key, args));
        }
    }

    public record Report(String job, UUID player, End end, int score, JobStats.Summary summary, @Nullable Path file) {
    }

    public static volatile BiPredicate<WashDrone, ServerPlayer> flying = (drone, player) -> drone.pilotId() == player.getId();

    private static final Map<String, JobRun> RUNS = new LinkedHashMap<>();
    private static @Nullable MinecraftServer current;
    private static @Nullable Report last;

    private JobServer() {
    }

    public static synchronized void tick(MinecraftServer server) {
        if (server != current) {
            RUNS.clear();
            current = server;
        }
        if (RUNS.isEmpty()) {
            return;
        }
        for (JobRun run : List.copyOf(RUNS.values())) {
            try {
                tickRun(server, run);
            } catch (RuntimeException e) {
                Washdown.LOG.error("Washdown: Auftrag {} abgebrochen", run.name, e);
                end(server, run, End.STOPPED);
            }
        }
    }

    public static boolean mayManage(ServerPlayer player) {
        return player.isCreative() || Commands.LEVEL_GAMEMASTERS.check(player.permissions());
    }

    public static synchronized boolean running(String name) {
        return RUNS.containsKey(JobNames.key(name));
    }

    public static synchronized @Nullable String phase(String name) {
        JobRun run = RUNS.get(JobNames.key(name));
        return run == null ? null : run.phase.name();
    }

    public static synchronized double coverage(String name) {
        JobRun run = RUNS.get(JobNames.key(name));
        return run == null ? -1.0 : run.coverage;
    }

    public static synchronized @Nullable Report lastReport() {
        return last;
    }

    private static @Nullable ServerPlayer pilot(MinecraftServer server, JobRun run) {
        ServerPlayer listed = server.getPlayerList().getPlayer(run.pilot);
        if (listed != null) {
            return listed;
        }
        ServerPlayer held = run.player.get();
        return held != null && !held.isRemoved() && !held.hasDisconnected() ? held : null;
    }

    private static void send(ServerPlayer player, CustomPacketPayload payload) {
        if (player.level().getServer().getPlayerList().getPlayer(player.getUUID()) == player) {
            Services.PLATFORM.sendToPlayer(player, payload);
        }
    }

    private static void tickRun(MinecraftServer server, JobRun run) {
        ServerPlayer pilot = pilot(server, run);
        if (pilot == null) {
            end(server, run, End.PILOT_GONE);
            return;
        }
        ServerLevel level = server.getLevel(run.dimension);
        if (level == null) {
            end(server, run, End.STOPPED);
            return;
        }
        if (WashdownRules.cleaningSpeedLevel(level) != run.speedLevel) {
            pilot.sendSystemMessage(Component.translatable("washdown.job.speed_changed", run.name, CleaningSpeed.label(run.speedLevel)));
            end(server, run, End.STOPPED);
            return;
        }
        run.phaseTicks++;
        if (run.phase == JobRun.Phase.WAITING) {
            WashDrone drone = pilot.level() == level ? pilotedDrone(pilot) : null;
            Job job = JobStore.get(server).find(run.name);
            if (drone != null && job != null) {
                beginCountdown(level, run, job, drone, pilot);
            } else if (run.phaseTicks > WAIT_TICKS || job == null) {
                pilot.sendSystemMessage(Component.translatable("washdown.job.wait_timeout", run.name));
                end(server, run, End.STOPPED);
            }
            return;
        }
        WashDrone drone = run.drone != null && level.getEntity(run.drone) instanceof WashDrone d && !d.isRemoved() ? d : null;
        if (drone == null) {
            end(server, run, End.DRONE_LOST);
            return;
        }
        if (!flying.test(drone, pilot)) {
            end(server, run, End.STOPPED);
            return;
        }
        if (run.phase == JobRun.Phase.COUNTDOWN) {
            if (run.phaseTicks >= COUNTDOWN_TICKS) {
                Job job = JobStore.get(server).find(run.name);
                if (job == null) {
                    end(server, run, End.DELETED);
                    return;
                }
                restore(level, job);
                run.phase = JobRun.Phase.RUNNING;
                run.phaseTicks = 0;
                run.drawn = drone.water().drawn();
                run.stage = drone.water().stage();
                pilot.sendOverlayMessage(Component.translatable("washdown.job.go", run.name));
                hud(pilot, run, level);
            } else if (run.phaseTicks % HUD_INTERVAL == 0) {
                hud(pilot, run, level);
            }
            return;
        }
        sample(level, run, drone);
        updateCoverage(level, run, false);
        int limit = WashdownRules.jobTimeLimit(level) * 60 * 20;
        if (run.coverage * 100.0 >= WashdownRules.targetCoverage(level) - 1.0e-9) {
            end(server, run, End.TARGET);
        } else if (limit > 0 && run.stats.ticks() >= limit) {
            end(server, run, End.TIME_LIMIT);
        } else if (run.phaseTicks % HUD_INTERVAL == 0) {
            hud(pilot, run, level);
        }
    }

    private static void sample(ServerLevel level, JobRun run, WashDrone drone) {
        boolean armed = drone.armed();
        run.stats.tick(armed && drone.mode() == FlightMode.ATTITUDE);
        double drawn = drone.water().drawn();
        run.stats.water(drawn - run.drawn);
        run.drawn = drawn;
        Vector3d nozzle = drone.water().nozzleWorld(new Vector3d());
        Vector3d dir = drone.water().jetDirection(drone.orientation(), new Vector3d());
        double wall = wallDistance(level, drone, nozzle, dir);
        boolean spraying = drone.water().valve().spraying();
        if (spraying && Double.isFinite(wall)) {
            run.stats.distance(wall);
        }
        run.stats.spray(spraying, drone.getX(), drone.getZ(), dir.x, dir.z);
        SprayStage stage = drone.water().stage();
        if (stage != run.stage) {
            run.stats.stageChange(wall);
            run.stage = stage;
        }
        double approach = run.recentSpeed(JobStats.TICK);
        run.track(drone.getX(), drone.getY(), drone.getZ());
        if (run.stats.contact(armed && touching(level, drone, nozzle)) && approach > drone.sim().spec().impactTolerance()) {
            run.stats.crash();
        }
        run.stats.loop(drone.water().loop());
        if (armed) {
            run.stats.tilt(tilt(drone));
        }
    }

    private static void updateCoverage(ServerLevel level, JobRun run, boolean force) {
        DirtStore store = DirtStore.get(level);
        int version = store.map().version();
        run.coverAge++;
        if (force || run.coverAge >= COVER_INTERVAL || version != run.version && run.coverAge >= COVER_MIN_INTERVAL) {
            run.version = version;
            run.coverAge = 0;
            run.coverage = JobRun.coverage(run.snapshotAmount, JobSnapshot.amount(store.map(), run.area));
        }
    }

    public static double wallDistance(Level level, Entity drone, Vector3d nozzle, Vector3d dir) {
        Vec3 from = new Vec3(nozzle.x, nozzle.y, nozzle.z);
        Vec3 to = from.add(dir.x * JET_RANGE, dir.y * JET_RANGE, dir.z * JET_RANGE);
        BlockHitResult hit = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, drone));
        return hit.getType() == HitResult.Type.MISS ? Double.POSITIVE_INFINITY : from.distanceTo(hit.getLocation());
    }

    public static boolean touching(Level level, WashDrone drone, Vector3d nozzle) {
        AABB box = drone.getBoundingBox();
        AABB probe = new AABB(box.minX - CONTACT_MARGIN, box.minY + CONTACT_FLOOR, box.minZ - CONTACT_MARGIN, box.maxX + CONTACT_MARGIN,
                box.maxY + CONTACT_MARGIN, box.maxZ + CONTACT_MARGIN);
        if (!level.noBlockCollision(drone, probe)) {
            return true;
        }
        if (drone.groundDistance() <= NOZZLE_GROUND) {
            return false;
        }
        AABB tip = new AABB(nozzle.x - NOZZLE_PROBE, nozzle.y - NOZZLE_PROBE, nozzle.z - NOZZLE_PROBE, nozzle.x + NOZZLE_PROBE, nozzle.y + NOZZLE_PROBE,
                nozzle.z + NOZZLE_PROBE);
        return !level.noBlockCollision(drone, tip);
    }

    public static double tilt(WashDrone drone) {
        double up = drone.orientation().transform(new Vector3d(0.0, 1.0, 0.0)).y;
        return Math.toDegrees(Math.acos(Math.clamp(up, -1.0, 1.0)));
    }

    public static synchronized void onCrash(WashDrone drone, float excess) {
        if (RUNS.isEmpty() || excess <= 0.0F) {
            return;
        }
        UUID id = drone.getUUID();
        for (JobRun run : RUNS.values()) {
            if (run.phase == JobRun.Phase.RUNNING && id.equals(run.drone)) {
                run.stats.crash();
            }
        }
    }

    private static void beginCountdown(ServerLevel level, JobRun run, Job job, WashDrone drone, ServerPlayer pilot) {
        run.drone = drone.getUUID();
        run.droneLabel = drone.label();
        run.phase = JobRun.Phase.COUNTDOWN;
        run.phaseTicks = 0;
        run.coverage = 0.0;
        pilot.sendSystemMessage(Component.translatable("washdown.job.countdown", job.name(), drone.label()));
        hud(pilot, run, level);
    }

    private static void hud(ServerPlayer pilot, JobRun run, ServerLevel level) {
        int phase = run.phase == JobRun.Phase.COUNTDOWN ? JobHudS2C.COUNTDOWN : run.phase == JobRun.Phase.RUNNING ? JobHudS2C.RUNNING : JobHudS2C.NONE;
        int countdown = run.phase == JobRun.Phase.COUNTDOWN ? Math.max(0, COUNTDOWN_TICKS - run.phaseTicks) : 0;
        send(pilot, new JobHudS2C(phase, countdown, run.stats.ticks(), (int) Math.round(run.coverage * 1000.0),
                WashdownRules.targetCoverage(level), WashdownRules.jobTimeLimit(level) * 60 * 20, 0));
    }

    private static synchronized void end(MinecraftServer server, JobRun run, End end) {
        RUNS.remove(run.key);
        ServerPlayer pilot = pilot(server, run);
        if (run.phase != JobRun.Phase.RUNNING) {
            if (pilot != null) {
                send(pilot, JobHudS2C.CLEAR);
                pilot.sendSystemMessage(Component.translatable("washdown.job.cancelled", run.name));
            }
            return;
        }
        ServerLevel level = server.getLevel(run.dimension);
        if (level != null) {
            updateCoverage(level, run, true);
        }
        JobStats.Summary summary = run.stats.summary(run.coverage);
        JobScore.Breakdown score = JobScore.score(summary, run.referenceSeconds);
        String date = Instant.now().truncatedTo(ChronoUnit.SECONDS).toString();
        Path file = appendReport(server, run.pilot, JobCsv.line(date, run.pilotName, run.name, end.id(), score.score(), summary, run.droneLabel, run.speedLevel));
        if (end == End.TARGET) {
            JobStore store = JobStore.get(server);
            Job job = store.find(run.name);
            if (job != null) {
                store.put(job.withBoard(JobEntry.insert(job.board(), new JobEntry(run.pilot, run.pilotName, score.score(), run.stats.ticks(),
                        (float) summary.coverage(), (float) summary.water(), System.currentTimeMillis(), run.speedLevel))));
            }
        }
        last = new Report(run.name, run.pilot, end, score.score(), summary, file);
        if (pilot != null) {
            send(pilot, new JobHudS2C(JobHudS2C.ENDED, 0, run.stats.ticks(), (int) Math.round(summary.coverage() * 1000.0),
                    level == null ? WashdownRules.TARGET_COVERAGE_DEFAULT : WashdownRules.targetCoverage(level), 0, score.score()));
            pilot.sendSystemMessage(Component.translatable("washdown.job.result." + end.id(), run.name, score.score()));
            pilot.sendSystemMessage(Component.translatable("washdown.job.result.details", clock(run.stats.ticks()), percent(summary.coverage()),
                    String.format(Locale.ROOT, "%.1f", summary.water()), String.format(Locale.ROOT, "%.1f", summary.distMean()),
                    String.format(Locale.ROOT, "%.1f", summary.distStd()), String.format(Locale.ROOT, "%.1f", summary.driftMax()), summary.contacts(),
                    summary.crashes(), summary.stageChanges(), String.format(Locale.ROOT, "%.0f", summary.attitudeSeconds()), summary.loops()));
        }
    }

    public static Path reportDir(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve("washdown").resolve("reports").toAbsolutePath().normalize();
    }

    public static @Nullable Path reportFile(MinecraftServer server, UUID player) {
        Path dir = reportDir(server);
        Path file = dir.resolve(player.toString() + ".csv").normalize();
        return file.startsWith(dir) ? file : null;
    }

    private static @Nullable Path appendReport(MinecraftServer server, UUID player, String line) {
        Path file = reportFile(server, player);
        if (file == null) {
            return null;
        }
        try {
            Files.createDirectories(file.getParent());
            String existing = Files.exists(file) ? new String(Files.readAllBytes(file), StandardCharsets.UTF_8) : "";
            String text = (JobCsv.needsHeader(existing) ? JobCsv.HEADER + "\n" : "") + line + "\n";
            Files.writeString(file, text, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            return file;
        } catch (IOException e) {
            Washdown.LOG.warn("Washdown: Bericht {} nicht geschrieben: {}", file, e.toString());
            return null;
        }
    }

    static String clock(int ticks) {
        int seconds = ticks / 20;
        return String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
    }

    static String percent(double coverage) {
        return String.format(Locale.ROOT, "%.0f", Math.floor(coverage * 100.0));
    }

    private static @Nullable ServerLevel level(MinecraftServer server, Job job) {
        Identifier id = Identifier.tryParse(job.dimension());
        return id == null ? null : server.getLevel(ResourceKey.create(Registries.DIMENSION, id));
    }

    private static int restore(ServerLevel level, Job job) {
        DirtStore store = DirtStore.get(level);
        int faces = JobSnapshot.restore(store.map(), new LevelSurface(level), job.area(), job.snapshot().data());
        store.setDirty();
        return faces;
    }

    public static @Nullable WashDrone pilotedDrone(ServerPlayer player) {
        for (WashDrone drone : player.level().getEntitiesOfClass(WashDrone.class, player.getBoundingBox().inflate(DroneServer.LINK_RANGE),
                d -> !d.isRemoved() && flying.test(d, player))) {
            return drone;
        }
        return null;
    }

    private static @Nullable ServerPlayer pilotNear(ServerLevel level, JobArea area) {
        ServerPlayer best = null;
        double bestDistance = PILOT_SEARCH;
        AABB box = new AABB(Vec3.atLowerCornerOf(area.min()), Vec3.atLowerCornerOf(area.max()).add(1.0, 1.0, 1.0)).inflate(PILOT_SEARCH);
        for (WashDrone drone : level.getEntitiesOfClass(WashDrone.class, box, d -> d.pilotId() != WashDrone.NO_PILOT && !d.isRemoved())) {
            if (level.getEntity(drone.pilotId()) instanceof ServerPlayer player && pilotedDrone(player) == drone) {
                double distance = area.distanceTo(drone.position());
                if (distance < bestDistance) {
                    best = player;
                    bestDistance = distance;
                }
            }
        }
        return best;
    }

    public static synchronized Outcome start(MinecraftServer server, @Nullable ServerPlayer requester, String rawName) {
        Job job = JobStore.get(server).find(rawName);
        if (job == null) {
            return Outcome.fail("washdown.job.error.unknown", JobNames.sanitize(rawName));
        }
        if (RUNS.containsKey(job.key())) {
            return Outcome.fail("washdown.job.error.running", job.name());
        }
        if (job.snapshot().amount() <= 0) {
            return Outcome.fail("washdown.job.error.empty", job.name());
        }
        ServerLevel level = level(server, job);
        if (level == null) {
            return Outcome.fail("washdown.job.error.dimension", job.name());
        }
        ServerPlayer pilot = null;
        WashDrone drone = null;
        if (requester != null && requester.level() == level) {
            drone = pilotedDrone(requester);
            pilot = drone == null ? null : requester;
        }
        if (pilot == null) {
            pilot = pilotNear(level, job.area());
            drone = pilot == null ? null : pilotedDrone(pilot);
        }
        ServerPlayer target = pilot != null ? pilot : requester;
        if (target == null) {
            return Outcome.fail("washdown.job.error.no_pilot", job.name());
        }
        for (JobRun other : RUNS.values()) {
            if (other.pilot.equals(target.getUUID())) {
                return Outcome.fail("washdown.job.error.pilot_busy", target.getPlainTextName(), other.name);
            }
        }
        JobRun run = new JobRun(job, target, level.dimension(), WashdownRules.cleaningSpeedLevel(level));
        RUNS.put(job.key(), run);
        if (drone != null) {
            beginCountdown(level, run, job, drone, target);
            return Outcome.ok("washdown.job.started", job.name(), target.getPlainTextName());
        }
        target.sendSystemMessage(Component.translatable("washdown.job.waiting", job.name(), WAIT_TICKS / 20));
        return Outcome.ok("washdown.job.started_waiting", job.name(), WAIT_TICKS / 20);
    }

    public static synchronized Outcome stop(MinecraftServer server, @Nullable ServerPlayer requester, String rawName) {
        Job job = JobStore.get(server).find(rawName);
        JobRun run = job == null ? null : RUNS.get(job.key());
        if (run == null) {
            return Outcome.fail("washdown.job.error.not_running", JobNames.sanitize(rawName));
        }
        if (requester != null && !mayManage(requester) && !requester.getUUID().equals(run.pilot)) {
            return Outcome.fail("washdown.job.error.permission");
        }
        end(server, run, End.STOPPED);
        return Outcome.ok("washdown.job.stopped", run.name);
    }

    public static synchronized Outcome reset(MinecraftServer server, String rawName) {
        Job job = JobStore.get(server).find(rawName);
        if (job == null) {
            return Outcome.fail("washdown.job.error.unknown", JobNames.sanitize(rawName));
        }
        JobRun run = RUNS.get(job.key());
        if (run != null) {
            end(server, run, End.STOPPED);
        }
        ServerLevel level = level(server, job);
        if (level == null) {
            return Outcome.fail("washdown.job.error.dimension", job.name());
        }
        int faces = restore(level, job);
        return Outcome.ok("washdown.job.reset", job.name(), faces);
    }

    public static synchronized Outcome delete(MinecraftServer server, String rawName) {
        JobStore store = JobStore.get(server);
        Job job = store.find(rawName);
        if (job == null) {
            return Outcome.fail("washdown.job.error.unknown", JobNames.sanitize(rawName));
        }
        JobRun run = RUNS.get(job.key());
        if (run != null) {
            end(server, run, End.DELETED);
        }
        store.remove(job.name());
        return Outcome.ok("washdown.job.deleted", job.name());
    }

    public static synchronized Outcome snapshot(MinecraftServer server, String rawName) {
        JobStore store = JobStore.get(server);
        Job job = store.find(rawName);
        if (job == null) {
            return Outcome.fail("washdown.job.error.unknown", JobNames.sanitize(rawName));
        }
        if (RUNS.containsKey(job.key())) {
            return Outcome.fail("washdown.job.error.running", job.name());
        }
        ServerLevel level = level(server, job);
        if (level == null) {
            return Outcome.fail("washdown.job.error.dimension", job.name());
        }
        JobSnapshot snapshot = JobSnapshot.capture(DirtStore.get(level).map(), job.area());
        if (snapshot.tooLarge()) {
            return Outcome.fail("washdown.job.error.too_many_faces", snapshot.faces(), JobSnapshot.MAX_FACES);
        }
        store.put(job.withSnapshot(snapshot));
        return Outcome.ok("washdown.job.snapshot", job.name(), snapshot.faces(), snapshot.amount());
    }

    public static synchronized Outcome create(ServerPlayer player, String rawName) {
        if (!mayManage(player)) {
            return Outcome.fail("washdown.job.error.permission");
        }
        ItemStack stack = marker(player);
        if (stack.isEmpty()) {
            return Outcome.fail("washdown.job.error.no_marker");
        }
        JobMarkerItem.Corners corners = JobMarkerItem.corners(stack);
        if (!corners.complete()) {
            return Outcome.fail("washdown.job.error.no_corners");
        }
        ServerLevel level = player.level();
        String dimension = level.dimension().identifier().toString();
        if (!dimension.equals(corners.dimension())) {
            return Outcome.fail("washdown.job.error.other_dimension");
        }
        JobArea area = JobArea.of(corners.a(), corners.b());
        if (!area.withinLimit()) {
            return Outcome.fail("washdown.job.error.too_big", area.size(), JobArea.MAX_SIDE);
        }
        if (area.distanceTo(player.position()) > REACH) {
            return Outcome.fail("washdown.job.error.too_far", (int) REACH);
        }
        String name = JobNames.sanitize(rawName);
        if (name.isEmpty()) {
            return Outcome.fail("washdown.job.error.name", JobNames.MAX_LENGTH);
        }
        JobStore store = JobStore.get(player.level().getServer());
        if (store.find(name) != null) {
            return Outcome.fail("washdown.job.error.exists", name);
        }
        if (store.full()) {
            return Outcome.fail("washdown.job.error.full", JobStore.MAX_JOBS);
        }
        JobSnapshot snapshot = JobSnapshot.capture(DirtStore.get(level).map(), area);
        if (snapshot.tooLarge()) {
            return Outcome.fail("washdown.job.error.too_many_faces", snapshot.faces(), JobSnapshot.MAX_FACES);
        }
        store.put(new Job(name, dimension, area, snapshot, List.of(), System.currentTimeMillis()));
        JobMarkerItem.write(stack, JobMarkerItem.Corners.NONE);
        if (area.flatLayer()) {
            player.sendSystemMessage(Component.translatable("washdown.job.flat").withStyle(ChatFormatting.GOLD));
        }
        return Outcome.ok("washdown.job.created", name, area.size(), snapshot.faces());
    }

    public static ItemStack marker(ServerPlayer player) {
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack stack = player.getItemInHand(hand);
            if (stack.getItem() instanceof JobMarkerItem) {
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }

    public static void markCorner(ServerPlayer player, ItemStack stack, BlockPos pos) {
        if (!mayManage(player)) {
            player.sendOverlayMessage(Component.translatable("washdown.job.error.permission"));
            return;
        }
        String dimension = player.level().dimension().identifier().toString();
        JobMarkerItem.Corners corners = JobMarkerItem.corners(stack);
        if (corners.a() == null || corners.b() != null || !dimension.equals(corners.dimension())) {
            JobMarkerItem.write(stack, new JobMarkerItem.Corners(pos.immutable(), null, dimension));
            player.sendOverlayMessage(Component.translatable("washdown.job.corner_first", JobMarkerItem.pos(pos)));
            return;
        }
        JobMarkerItem.Corners next = new JobMarkerItem.Corners(corners.a(), pos.immutable(), dimension);
        JobMarkerItem.write(stack, next);
        player.sendOverlayMessage(Component.translatable("washdown.job.corner_second", JobMarkerItem.pos(pos)));
        send(player, data(player, JobDataS2C.CREATE, preview(player.level(), next)));
    }

    public static JobDataS2C.Preview preview(ServerLevel level, JobMarkerItem.Corners corners) {
        if (!corners.complete()) {
            return JobDataS2C.NO_PREVIEW;
        }
        JobArea area = JobArea.of(corners.a(), corners.b());
        if (!level.dimension().identifier().toString().equals(corners.dimension())) {
            return new JobDataS2C.Preview(area.sizeX(), area.sizeY(), area.sizeZ(), 0, 0, JobDataS2C.STATUS_OTHER_DIMENSION);
        }
        if (!area.withinLimit()) {
            return new JobDataS2C.Preview(area.sizeX(), area.sizeY(), area.sizeZ(), 0, 0, JobDataS2C.STATUS_TOO_BIG);
        }
        JobSnapshot snapshot = JobSnapshot.capture(DirtStore.get(level).map(), area);
        return new JobDataS2C.Preview(area.sizeX(), area.sizeY(), area.sizeZ(), snapshot.faces(), snapshot.amount(),
                snapshot.tooLarge() ? JobDataS2C.STATUS_TOO_MANY_FACES : JobDataS2C.STATUS_OK);
    }

    public static void openOverview(ServerPlayer player) {
        send(player, data(player, JobDataS2C.OVERVIEW, JobDataS2C.NO_PREVIEW));
    }

    public static synchronized JobDataS2C data(ServerPlayer player, int mode, JobDataS2C.Preview preview) {
        MinecraftServer server = player.level().getServer();
        String dimension = player.level().dimension().identifier().toString();
        List<JobDataS2C.Row> rows = new ArrayList<>();
        for (Job job : JobStore.get(server).all()) {
            boolean here = job.dimension().equals(dimension);
            int distance = here ? (int) Math.round(job.area().distanceTo(player.position())) : -1;
            JobRun run = RUNS.get(job.key());
            List<JobDataS2C.Line> board = new ArrayList<>();
            for (JobEntry entry : job.board()) {
                board.add(new JobDataS2C.Line(entry.name(), entry.score(), entry.ticks(), Math.round(entry.coverage() * 1000.0F), entry.speed()));
            }
            rows.add(new JobDataS2C.Row(job.name(), job.area().sizeX(), job.area().sizeY(), job.area().sizeZ(), job.snapshot().faces(),
                    job.snapshot().amount(), run == null ? "" : run.pilotName, distance, board));
        }
        rows.sort(Comparator.comparingInt((JobDataS2C.Row row) -> row.distance() < 0 ? Integer.MAX_VALUE : row.distance())
                .thenComparing(JobDataS2C.Row::name));
        return new JobDataS2C(mode, preview, mayManage(player), rows);
    }

    public static void onAction(ServerPlayer player, JobActionC2S payload) {
        if (player.isSpectator() || marker(player).isEmpty()) {
            return;
        }
        MinecraftServer server = player.level().getServer();
        Outcome outcome = switch (payload.action()) {
            case JobActionC2S.OPEN -> null;
            case JobActionC2S.CREATE -> create(player, payload.name());
            case JobActionC2S.CLEAR -> {
                JobMarkerItem.write(marker(player), JobMarkerItem.Corners.NONE);
                yield Outcome.ok("washdown.job.corners_cleared");
            }
            case JobActionC2S.STOP -> {
                Outcome denied = check(player, payload.name(), false);
                yield denied != null ? denied : stop(server, player, payload.name());
            }
            case JobActionC2S.START, JobActionC2S.RESET, JobActionC2S.DELETE, JobActionC2S.SNAPSHOT -> {
                Outcome denied = check(player, payload.name(), true);
                if (denied != null) {
                    yield denied;
                }
                yield switch (payload.action()) {
                    case JobActionC2S.START -> start(server, player, payload.name());
                    case JobActionC2S.RESET -> reset(server, payload.name());
                    case JobActionC2S.DELETE -> delete(server, payload.name());
                    default -> snapshot(server, payload.name());
                };
            }
            default -> Outcome.fail("washdown.job.error.unknown_action");
        };
        if (outcome != null) {
            player.sendSystemMessage(outcome.message());
        }
        if (payload.action() == JobActionC2S.CREATE && outcome != null && !outcome.ok()) {
            ItemStack stack = marker(player);
            send(player, data(player, JobDataS2C.CREATE, preview(player.level(), JobMarkerItem.corners(stack))));
            return;
        }
        send(player, data(player, payload.action() == JobActionC2S.OPEN ? JobDataS2C.OVERVIEW : JobDataS2C.REFRESH,
                JobDataS2C.NO_PREVIEW));
    }

    private static @Nullable Outcome check(ServerPlayer player, String rawName, boolean manage) {
        if (manage && !mayManage(player)) {
            return Outcome.fail("washdown.job.error.permission");
        }
        Job job = JobStore.get(player.level().getServer()).find(rawName);
        if (job == null) {
            return Outcome.fail("washdown.job.error.unknown", JobNames.sanitize(rawName));
        }
        if (!job.dimension().equals(player.level().dimension().identifier().toString()) || job.area().distanceTo(player.position()) > REACH) {
            return Outcome.fail("washdown.job.error.too_far", (int) REACH);
        }
        return null;
    }
}
