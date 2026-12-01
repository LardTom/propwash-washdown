package de.lardtom.washdown.job;

import de.lardtom.washdown.sim.water.SprayStage;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

import java.lang.ref.WeakReference;
import java.util.UUID;

final class JobRun {
    static final int TRAIL = 5;
    enum Phase {
        WAITING,
        COUNTDOWN,
        RUNNING
    }

    final String key;
    final String name;
    final UUID pilot;
    final String pilotName;
    final WeakReference<ServerPlayer> player;
    final ResourceKey<Level> dimension;
    final JobArea area;
    final int snapshotAmount;
    final int speedLevel;
    final double referenceSeconds;
    final JobStats stats = new JobStats();
    Phase phase = Phase.WAITING;
    int phaseTicks;
    @Nullable UUID drone;
    String droneLabel = "";
    SprayStage stage = SprayStage.OFF;
    double drawn;
    double coverage;
    int version = Integer.MIN_VALUE;
    int coverAge;
    final double[] trail = new double[3 * TRAIL];
    int trailCount;

    void track(double x, double y, double z) {
        int i = this.trailCount % TRAIL * 3;
        this.trail[i] = x;
        this.trail[i + 1] = y;
        this.trail[i + 2] = z;
        this.trailCount++;
    }

    double recentSpeed(double tick) {
        if (this.trailCount < TRAIL) {
            return 0.0;
        }
        int now = (this.trailCount - 1) % TRAIL * 3;
        int old = this.trailCount % TRAIL * 3;
        double dx = this.trail[now] - this.trail[old];
        double dy = this.trail[now + 1] - this.trail[old + 1];
        double dz = this.trail[now + 2] - this.trail[old + 2];
        return Math.sqrt(dx * dx + dy * dy + dz * dz) / ((TRAIL - 1) * tick);
    }

    JobRun(Job job, ServerPlayer player, ResourceKey<Level> dimension, int speedLevel) {
        this.key = job.key();
        this.name = job.name();
        this.pilot = player.getUUID();
        this.pilotName = player.getPlainTextName();
        this.player = new WeakReference<>(player);
        this.dimension = dimension;
        this.area = job.area();
        this.snapshotAmount = job.snapshot().amount();
        this.speedLevel = speedLevel;
        this.referenceSeconds = JobScore.referenceSeconds(job.snapshot().cellSeconds(), job.snapshot().chemical(), speedLevel);
    }

    static double coverage(int snapshot, int now) {
        if (snapshot <= 0) {
            return 0.0;
        }
        return Math.clamp((snapshot - Math.max(0, now)) / (double) snapshot, 0.0, 1.0);
    }
}
