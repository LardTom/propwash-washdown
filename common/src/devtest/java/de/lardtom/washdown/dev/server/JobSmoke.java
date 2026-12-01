package de.lardtom.washdown.dev.server;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import de.lardtom.washdown.dirt.DirtCommands;
import de.lardtom.washdown.dirt.DirtFace;
import de.lardtom.washdown.dirt.DirtKind;
import de.lardtom.washdown.dirt.DirtMap;
import de.lardtom.washdown.dirt.DirtStore;
import de.lardtom.washdown.drone.WashDrone;
import de.lardtom.washdown.job.Job;
import de.lardtom.washdown.job.JobArea;
import de.lardtom.washdown.job.JobCsv;
import de.lardtom.washdown.job.JobMarkerItem;
import de.lardtom.washdown.job.JobRegistry;
import de.lardtom.washdown.job.JobServer;
import de.lardtom.washdown.job.JobSnapshot;
import de.lardtom.washdown.job.JobStore;
import de.lardtom.washdown.job.net.JobActionC2S;
import de.lardtom.washdown.platform.Services;
import de.lardtom.washdown.registry.WashdownEntities;
import de.lardtom.washdown.sim.FlightMode;
import de.lardtom.washdown.water.Cleaning;
import de.lardtom.washdown.water.JetHit;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.BiPredicate;
import java.util.function.Consumer;

final class JobSmoke {
    static final int OFFSET_X = 128;
    static final String RAW_NAME = "  ../Smoke Wand-1§";
    static final String NAME = "Smoke Wand-1";
    static final int COUNTDOWN_TIMEOUT = 100;
    static final int CLEAN_TIMEOUT = 400;
    static final int MAX_HITS = 200;

    private final Consumer<String> line;
    private final Consumer<String> fail;
    private final List<String> notes = new ArrayList<>();
    private BlockPos base = BlockPos.ZERO;
    private BlockPos from = BlockPos.ZERO;
    private BlockPos to = BlockPos.ZERO;
    private JobArea area = JobArea.of(BlockPos.ZERO, BlockPos.ZERO);
    private @Nullable ServerPlayer pilot;
    private int droneId = -1;
    private int stage = -1;
    private int stageTicks;
    private boolean done;
    private double midCoverage = -1.0;
    private BiPredicate<WashDrone, ServerPlayer> flying = JobServer.flying;

    JobSmoke(Consumer<String> line, Consumer<String> fail) {
        this.line = line;
        this.fail = fail;
    }

    boolean done() {
        return this.done;
    }

    void start(ServerLevel level, BlockPos spawn) {
        this.base = spawn.offset(OFFSET_X, 0, 0);
        force(level, true);
        this.stage = 0;
    }

    private void force(ServerLevel level, boolean on) {
        for (int cx = (this.base.getX() - 4) >> 4; cx <= (this.base.getX() + 12) >> 4; cx++) {
            for (int cz = (this.base.getZ() - 4) >> 4; cz <= (this.base.getZ() + 12) >> 4; cz++) {
                level.setChunkForced(cx, cz, on);
            }
        }
    }

    private void fail(String text) {
        this.fail.accept("Auftrag: " + text);
    }

    private void next(int stage) {
        this.stage = stage;
        this.stageTicks = 0;
    }

    void tick(ServerLevel level) {
        if (this.done || this.stage < 0) {
            return;
        }
        this.stageTicks++;
        try {
            switch (this.stage) {
                case 0 -> {
                    if (level.isPositionEntityTicking(this.base) && level.isPositionEntityTicking(this.base.offset(8, 0, 8))) {
                        this.build(level);
                    } else if (this.stageTicks > 400) {
                        this.fail("Chunks nicht geladen");
                        this.finish(level);
                    }
                }
                case 1 -> this.awaitRunning(level, 2);
                case 2 -> this.clean(level);
                case 3 -> this.results(level);
                case 4 -> this.awaitRunning(level, 5);
                case 5 -> this.stopSecond(level);
                default -> {
                }
            }
        } catch (RuntimeException e) {
            this.fail("Ausnahme " + e);
            this.finish(level);
        }
    }

    private ServerPlayer player(ServerLevel level, String name, int id, GameType mode, double x, double y, double z) {
        ServerPlayer player = Services.PLATFORM.fakePlayer(level, new GameProfile(UUID.fromString(String.format(Locale.ROOT, "00000000-0000-0000-0000-0000000000%02x", id)), name));
        player.setGameMode(mode);
        player.snapTo(x, y, z, 0.0F, 0.0F);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(JobRegistry.marker()));
        return player;
    }

    private void build(ServerLevel level) {
        MinecraftServer server = level.getServer();
        int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING, this.base.getX(), this.base.getZ());
        this.from = new BlockPos(this.base.getX(), ground, this.base.getZ() + 6);
        this.to = this.from.offset(4, 3, 0);
        for (BlockPos p : BlockPos.betweenClosed(this.from, this.to)) {
            level.setBlock(p, Blocks.STONE.defaultBlockState(), 3);
        }
        int filled = DirtCommands.fill(level, this.from, this.to, DirtKind.DIRT, DirtFace.MAX_AMOUNT);
        ServerPlayer pilot = this.player(level, "SmokeJobPilot", 0x3a, GameType.CREATIVE, this.base.getX() + 2.5, ground, this.base.getZ() + 2.5);
        ServerPlayer guest = this.player(level, "SmokeJobGuest", 0x3b, GameType.SURVIVAL, this.base.getX() + 3.5, ground, this.base.getZ() + 2.5);
        ServerPlayer far = this.player(level, "SmokeJobFar", 0x3c, GameType.CREATIVE, this.base.getX() + 200.5, ground, this.base.getZ() + 2.5);
        this.pilot = pilot;
        ItemStack stack = pilot.getMainHandItem();
        ItemStack guestStack = guest.getMainHandItem();
        JobServer.markCorner(guest, guestStack, this.from);
        boolean guestDenied = JobMarkerItem.corners(guestStack).a() == null && !JobServer.create(guest, NAME).ok();
        JobServer.markCorner(pilot, stack, this.from);
        JobServer.markCorner(pilot, stack, this.from.offset(JobArea.MAX_SIDE, 0, 0));
        boolean tooBig = !JobServer.create(pilot, "Zu groß").ok();
        boolean viaItem = useOn(pilot, this.from.offset(-1, 0, -1)) && useOn(pilot, this.to.offset(1, 1, 1));
        boolean cornersSet = JobMarkerItem.corners(stack).complete();
        stack.use(level, pilot, InteractionHand.MAIN_HAND);
        JobServer.Outcome created = JobServer.create(pilot, RAW_NAME);
        JobStore store = JobStore.get(server);
        Job job = store.find(NAME);
        if (!created.ok() || job == null) {
            this.fail("nicht angelegt: " + created.message().getString());
            this.finish(level);
            return;
        }
        this.area = job.area();
        boolean cornersCleared = !JobMarkerItem.corners(stack).complete();
        JobServer.markCorner(pilot, stack, this.from.offset(-1, 0, -1));
        JobServer.markCorner(pilot, stack, this.to.offset(1, 1, 1));
        boolean duplicate = !JobServer.create(pilot, "smoke wand-1").ok();
        boolean badName = !JobServer.create(pilot, "§§§ ///").ok();
        List<String> dummies = new ArrayList<>();
        for (int i = 0; store.size() < JobStore.MAX_JOBS; i++) {
            String name = "Füller " + i;
            BlockPos p = this.base.offset(0, 100, 0);
            store.put(new Job(name, job.dimension(), JobArea.of(p, p), new JobSnapshot(new long[0], 0, 0, 0.0, false), List.of(), 0L));
            dummies.add(name);
        }
        boolean full = !JobServer.create(pilot, "Noch einer").ok();
        for (String name : dummies) {
            store.remove(name);
        }
        JobMarkerItem.write(stack, JobMarkerItem.Corners.NONE);
        WashDrone drone = WashdownEntities.wd4().create(level, EntitySpawnReason.COMMAND);
        if (drone == null) {
            throw new IllegalStateException("WD-4 nicht erzeugt");
        }
        drone.snapTo(this.base.getX() + 2.5, ground, this.base.getZ() + 3.5, 0.0F, 0.0F);
        drone.initFromItem(0.0F, 1.0F);
        drone.setModeState(FlightMode.POSITION);
        level.addFreshEntity(drone);
        this.droneId = drone.getId();
        this.flying = JobServer.flying;
        BiPredicate<WashDrone, ServerPlayer> real = this.flying;
        JobServer.onAction(far, new JobActionC2S(JobActionC2S.START, NAME));
        boolean farDenied = !JobServer.running(NAME);
        JobServer.onAction(guest, new JobActionC2S(JobActionC2S.START, NAME));
        boolean guestStartDenied = !JobServer.running(NAME);
        JobServer.Outcome started = JobServer.start(server, pilot, NAME);
        String phase = JobServer.phase(NAME);
        JobServer.flying = (d, p) -> d.getId() == this.droneId && p == pilot || real.test(d, p);
        String state = String.format(Locale.ROOT, "Auftrag „%s“ aus „%s“: %s, %d Flächen (Menge %d) im Schnappschuss, %d Flächen verschmutzt; abgelehnt: Gast ohne Rechte %s, "
                        + "zu groß %s, doppelt %s, ungültiger Name %s, 65. Auftrag %s, Start aus 200 m %s, Start durch Gast %s; Ecken nach dem Anlegen gelöscht %s; Start %s, Phase %s",
                job.name(), RAW_NAME.strip(), job.area().size(), job.snapshot().faces(), job.snapshot().amount(), filled, guestDenied, tooBig, duplicate, badName,
                full, farDenied, guestStartDenied, cornersCleared, started.ok(), phase) + ", Ecken über das Item " + (viaItem && cornersSet);
        if (!guestDenied || !tooBig || !duplicate || !badName || !full || !farDenied || !guestStartDenied || !cornersCleared || !started.ok()
                || !"WAITING".equals(phase) || !viaItem || !cornersSet || job.snapshot().faces() <= 0 || job.snapshot().amount() <= 0) {
            this.fail(state);
            this.finish(level);
            return;
        }
        this.line.accept(state);
        this.next(1);
    }

    private static boolean useOn(ServerPlayer player, BlockPos pos) {
        ItemStack stack = player.getMainHandItem();
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        return stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit)).consumesAction();
    }

    private int amount(ServerLevel level) {
        return JobSnapshot.amount(DirtStore.get(level).map(), this.area);
    }

    private void awaitRunning(ServerLevel level, int next) {
        String phase = JobServer.phase(NAME);
        if ("RUNNING".equals(phase)) {
            Job job = JobStore.get(level.getServer()).find(NAME);
            int now = this.amount(level);
            if (job == null || now != job.snapshot().amount()) {
                this.fail("Start setzt den Schmutz nicht zurück: " + now);
                this.finish(level);
                return;
            }
            this.notes.add("Warten, Countdown und Los nach " + this.stageTicks + " Ticks");
            this.next(next);
        } else if (this.stageTicks > COUNTDOWN_TIMEOUT) {
            this.fail("Countdown endet nicht, Phase " + phase);
            this.finish(level);
        }
    }

    private void clean(ServerLevel level) {
        if (!JobServer.running(NAME)) {
            this.next(3);
            return;
        }
        WashDrone drone = level.getEntity(this.droneId) instanceof WashDrone d ? d : null;
        if (this.stageTicks == 5 && drone != null) {
            drone.applyImpact(level, (float) (drone.sim().spec().impactTolerance() + 2.0));
        }
        if (this.stageTicks == 10) {
            this.midCoverage = JobServer.coverage(NAME);
        }
        if (this.stageTicks > CLEAN_TIMEOUT) {
            this.fail("Abdeckung nicht erreicht: " + JobServer.coverage(NAME));
            this.finish(level);
            return;
        }
        if (this.stageTicks < 3) {
            return;
        }
        DirtMap map = DirtStore.get(level).map();
        List<JetHit> hits = new ArrayList<>();
        for (BlockPos p : BlockPos.betweenClosed(this.area.min(), this.area.max())) {
            for (Direction dir : Direction.values()) {
                DirtFace face = map.get(p, dir);
                if (face == null || !face.dirty() || hits.size() >= MAX_HITS) {
                    continue;
                }
                Vec3 point = Vec3.atCenterOf(p).add(dir.getStepX() * 0.5, dir.getStepY() * 0.5, dir.getStepZ() * 0.5);
                hits.add(new JetHit(p.immutable(), dir, point, 0.4, 0.06, 60.0, 1.0, false));
            }
        }
        if (!hits.isEmpty() && this.pilot != null) {
            Cleaning.sink.apply(level, this.pilot, hits);
        }
    }

    private int command(MinecraftServer server, String text) {
        CommandSourceStack source = server.createCommandSourceStack().withSuppressedOutput();
        try {
            return server.getCommands().getDispatcher().execute(text, source);
        } catch (CommandSyntaxException e) {
            this.fail("Befehl „" + text + "“: " + e.getMessage());
            return -1;
        }
    }

    private @Nullable List<String> csv(MinecraftServer server) {
        if (this.pilot == null) {
            return null;
        }
        Path file = JobServer.reportFile(server, this.pilot.getUUID());
        if (file == null || !Files.isRegularFile(file)) {
            return null;
        }
        try {
            return Files.readAllLines(file, StandardCharsets.UTF_8);
        } catch (IOException e) {
            return null;
        }
    }

    private void results(ServerLevel level) {
        MinecraftServer server = level.getServer();
        JobServer.Report report = JobServer.lastReport();
        Job job = JobStore.get(server).find(NAME);
        List<String> csv = this.csv(server);
        boolean reportOk = report != null && report.end() == JobServer.End.TARGET && report.summary().coverage() >= 0.95 && report.score() > 0
                && report.summary().crashes() == 1 && this.pilot != null && report.player().equals(this.pilot.getUUID());
        boolean boardOk = job != null && job.board().size() == 1 && report != null && job.board().getFirst().score() == report.score()
                && this.pilot != null && job.board().getFirst().player().equals(this.pilot.getUUID());
        boolean csvOk = csv != null && csv.size() == 2 && csv.getFirst().equals(JobCsv.HEADER) && csv.get(1).contains(",Smoke Wand-1,target,")
                && report != null && report.file() != null && report.file().getFileName().toString().equals(this.pilot.getUUID() + ".csv")
                && report.file().startsWith(JobServer.reportDir(server));
        int top = this.command(server, "washdown job top " + NAME);
        int list = this.command(server, "washdown job list");
        int reset = this.command(server, "washdown job reset " + NAME);
        int after = this.amount(level);
        boolean resetOk = reset == 1 && job != null && after == job.snapshot().amount();
        int snapshot = this.command(server, "washdown job snapshot " + NAME);
        String state = String.format(Locale.ROOT, "Lauf 1: Ende %s, Punkte %d, Abdeckung %.1f %% (nach 10 Ticks %.1f %%), Zeit %.1f s, Wasser %.1f l, Abstürze %d; "
                        + "Bestenliste %d Eintrag, CSV %s Zeilen (%s); /washdown job top %d, list %d, reset %d (Menge %d von %d), snapshot %d; %s",
                report == null ? "-" : report.end(), report == null ? -1 : report.score(), report == null ? -1.0 : report.summary().coverage() * 100.0,
                this.midCoverage * 100.0, report == null ? -1.0 : report.summary().seconds(), report == null ? -1.0 : report.summary().water(),
                report == null ? -1 : report.summary().crashes(), job == null ? -1 : job.board().size(), csv == null ? "keine" : Integer.toString(csv.size()),
                csv == null || csv.size() < 2 ? "-" : csv.get(1), top, list, reset, after, job == null ? -1 : job.snapshot().amount(), snapshot,
                String.join(", ", this.notes));
        if (!reportOk || !boardOk || !csvOk || top != 1 || list < 1 || !resetOk || snapshot != 1 || this.midCoverage < 0.0) {
            this.fail(state);
            this.finish(level);
            return;
        }
        this.line.accept(state);
        JobServer.Outcome again = JobServer.start(server, this.pilot, NAME);
        if (!again.ok()) {
            this.fail("zweiter Start: " + again.message().getString());
            this.finish(level);
            return;
        }
        this.next(4);
    }

    private void stopSecond(ServerLevel level) {
        MinecraftServer server = level.getServer();
        if (this.stageTicks < 10) {
            return;
        }
        JobServer.Outcome stopped = JobServer.stop(server, this.pilot, NAME);
        List<String> csv = this.csv(server);
        Job job = JobStore.get(server).find(NAME);
        boolean csvOk = csv != null && csv.size() == 3 && csv.get(2).contains(",Smoke Wand-1,stopped,");
        int deleted = this.command(server, "washdown job delete " + NAME);
        boolean gone = JobStore.get(server).find(NAME) == null;
        String state = String.format(Locale.ROOT, "Lauf 2: gestoppt %s, CSV %s Zeilen, Bestenliste weiter %d Eintrag, gelöscht %d, weg %s",
                stopped.ok(), csv == null ? "keine" : Integer.toString(csv.size()), job == null ? -1 : job.board().size(), deleted, gone);
        if (!stopped.ok() || !csvOk || job == null || job.board().size() != 1 || deleted != 1 || !gone) {
            this.fail(state);
        } else {
            this.line.accept(state);
        }
        this.finish(level);
    }

    void finish(ServerLevel level) {
        if (this.done) {
            return;
        }
        this.done = true;
        JobServer.flying = this.flying;
        if (level.getEntity(this.droneId) instanceof WashDrone drone) {
            drone.discard();
        }
        force(level, false);
    }
}
