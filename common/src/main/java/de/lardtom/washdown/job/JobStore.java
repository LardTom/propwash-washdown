package de.lardtom.washdown.job;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import de.lardtom.washdown.Washdown;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class JobStore extends SavedData {
    public static final int FORMAT = 1;
    public static final int MAX_JOBS = 64;
    private static final Codec<JobStore> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.optionalFieldOf("format", FORMAT).forGetter(store -> FORMAT),
            Job.CODEC.listOf().optionalFieldOf("jobs", List.of()).forGetter(store -> List.copyOf(store.jobs.values()))
    ).apply(i, (format, jobs) -> new JobStore(jobs)));
    public static final SavedDataType<JobStore> TYPE = new SavedDataType<>(Washdown.id("jobs"), JobStore::new, CODEC, null);

    private final Map<String, Job> jobs = new LinkedHashMap<>();

    public JobStore() {
    }

    private JobStore(List<Job> loaded) {
        for (Job job : loaded) {
            if (job.usable() && this.jobs.size() < MAX_JOBS) {
                this.jobs.putIfAbsent(job.key(), job);
            }
        }
    }

    public static JobStore get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(TYPE);
    }

    public @Nullable Job find(String name) {
        return this.jobs.get(JobNames.key(name));
    }

    public List<Job> all() {
        return new ArrayList<>(this.jobs.values());
    }

    public int size() {
        return this.jobs.size();
    }

    public boolean full() {
        return this.jobs.size() >= MAX_JOBS;
    }

    public void put(Job job) {
        this.jobs.put(job.key(), job);
        this.setDirty();
    }

    public @Nullable Job remove(String name) {
        Job removed = this.jobs.remove(JobNames.key(name));
        if (removed != null) {
            this.setDirty();
        }
        return removed;
    }
}
