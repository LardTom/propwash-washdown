package de.lardtom.washdown.job;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import de.lardtom.washdown.dirt.CleaningSpeed;
import net.minecraft.core.UUIDUtil;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

public record JobEntry(UUID player, String name, int score, int ticks, float coverage, float water, long when, int speed) {
    public static final int BOARD_SIZE = 10;
    public static final int MAX_PLAYER_NAME = 16;
    public static final Codec<JobEntry> CODEC = RecordCodecBuilder.create(i -> i.group(
            UUIDUtil.CODEC.fieldOf("player").forGetter(JobEntry::player),
            Codec.STRING.optionalFieldOf("name", "").forGetter(JobEntry::name),
            Codec.INT.optionalFieldOf("score", 0).forGetter(JobEntry::score),
            Codec.INT.optionalFieldOf("ticks", 0).forGetter(JobEntry::ticks),
            Codec.FLOAT.optionalFieldOf("coverage", 0.0F).forGetter(JobEntry::coverage),
            Codec.FLOAT.optionalFieldOf("water", 0.0F).forGetter(JobEntry::water),
            Codec.LONG.optionalFieldOf("when", 0L).forGetter(JobEntry::when),
            Codec.INT.optionalFieldOf("speed", CleaningSpeed.REFERENCE).forGetter(JobEntry::speed)
    ).apply(i, JobEntry::new));
    public static final Comparator<JobEntry> ORDER = Comparator.comparingInt(JobEntry::score).reversed().thenComparingInt(JobEntry::ticks)
            .thenComparingLong(JobEntry::when);

    public JobEntry {
        name = name == null ? "" : name.length() > MAX_PLAYER_NAME ? name.substring(0, MAX_PLAYER_NAME) : name;
        score = Math.clamp(score, 0, JobScore.MAX);
        ticks = Math.max(0, ticks);
        coverage = Float.isFinite(coverage) ? Math.clamp(coverage, 0.0F, 1.0F) : 0.0F;
        water = Float.isFinite(water) ? Math.max(0.0F, water) : 0.0F;
        speed = CleaningSpeed.clamp(speed);
    }

    public static List<JobEntry> insert(List<JobEntry> board, JobEntry entry) {
        List<JobEntry> out = new ArrayList<>(board);
        out.add(entry);
        out.sort(ORDER);
        return out.size() > BOARD_SIZE ? List.copyOf(out.subList(0, BOARD_SIZE)) : List.copyOf(out);
    }
}
