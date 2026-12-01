package de.lardtom.washdown.job;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;

import java.util.List;
import java.util.stream.LongStream;

public record Job(String name, String dimension, JobArea area, JobSnapshot snapshot, List<JobEntry> board, long created) {
    public static final Codec<Job> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("name").forGetter(Job::name),
            Codec.STRING.optionalFieldOf("dimension", "minecraft:overworld").forGetter(Job::dimension),
            BlockPos.CODEC.fieldOf("min").forGetter(job -> job.area().min()),
            BlockPos.CODEC.fieldOf("max").forGetter(job -> job.area().max()),
            Codec.LONG_STREAM.optionalFieldOf("snapshot", LongStream.empty()).forGetter(job -> LongStream.of(job.snapshot().data())),
            Codec.INT.optionalFieldOf("faces", 0).forGetter(job -> job.snapshot().faces()),
            Codec.INT.optionalFieldOf("amount", 0).forGetter(job -> job.snapshot().amount()),
            Codec.DOUBLE.optionalFieldOf("cell_seconds", 0.0).forGetter(job -> job.snapshot().cellSeconds()),
            Codec.BOOL.optionalFieldOf("chemical", false).forGetter(job -> job.snapshot().chemical()),
            JobEntry.CODEC.listOf().optionalFieldOf("board", List.of()).forGetter(Job::board),
            Codec.LONG.optionalFieldOf("created", 0L).forGetter(Job::created)
    ).apply(i, (name, dimension, min, max, data, faces, amount, seconds, chemical, board, created) -> new Job(name, dimension, JobArea.of(min, max),
            new JobSnapshot(data.toArray(), faces, amount, seconds, chemical), board, created)));

    public Job {
        name = JobNames.sanitize(name);
        long[] data = snapshot.data();
        if (data.length % JobSnapshot.LONGS_PER_FACE != 0 || data.length / JobSnapshot.LONGS_PER_FACE > JobSnapshot.MAX_FACES) {
            snapshot = new JobSnapshot(new long[0], 0, 0, 0.0, false);
        } else {
            snapshot = new JobSnapshot(data, Math.clamp(snapshot.faces(), 0, JobSnapshot.MAX_FACES), Math.max(0, snapshot.amount()),
                    Double.isFinite(snapshot.cellSeconds()) ? Math.max(0.0, snapshot.cellSeconds()) : 0.0, snapshot.chemical());
        }
        board = board == null ? List.of() : board.size() > JobEntry.BOARD_SIZE ? List.copyOf(board.subList(0, JobEntry.BOARD_SIZE)) : List.copyOf(board);
    }

    public String key() {
        return JobNames.key(this.name);
    }

    public boolean usable() {
        return !this.name.isEmpty() && this.area.withinLimit();
    }

    public Job withSnapshot(JobSnapshot next) {
        return new Job(this.name, this.dimension, this.area, next, this.board, this.created);
    }

    public Job withBoard(List<JobEntry> next) {
        return new Job(this.name, this.dimension, this.area, this.snapshot, next, this.created);
    }
}
