package de.lardtom.washdown.job;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import de.lardtom.washdown.dirt.CleaningSpeed;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JobStoreTest {
    @Test
    void jobSurvivesEncodeAndDecode() {
        long[] data = {new BlockPos(3, 64, -2).asLong(), 2L, 0x1F1F1F1F1F1F1F1FL, 0x2E2E2E2E2E2E2E2EL};
        List<JobEntry> board = List.of(new JobEntry(UUID.fromString("00000000-0000-0000-0000-0000000000aa"), "Lard_Tom", 812, 1660, 0.953F, 21.5F,
                1764518400000L, -2));
        Job job = new Job("Fassade Süd", "minecraft:overworld", JobArea.of(new BlockPos(0, 64, -5), new BlockPos(4, 70, -5)),
                new JobSnapshot(data, 1, 240, 3.5, true), board, 123L);
        JsonElement json = Job.CODEC.encodeStart(JsonOps.INSTANCE, job).getOrThrow();
        Job back = Job.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
        assertEquals(job.name(), back.name());
        assertEquals(job.dimension(), back.dimension());
        assertEquals(job.area(), back.area());
        assertArrayEquals(job.snapshot().data(), back.snapshot().data());
        assertEquals(job.snapshot().faces(), back.snapshot().faces());
        assertEquals(job.snapshot().amount(), back.snapshot().amount());
        assertEquals(job.snapshot().cellSeconds(), back.snapshot().cellSeconds(), 1.0e-12);
        assertEquals(job.snapshot().chemical(), back.snapshot().chemical());
        assertEquals(job.board(), back.board());
        assertEquals(job.created(), back.created());
    }

    @Test
    void tamperedSavesAreCleanedOnLoad() {
        long[] odd = {1L, 2L, 3L};
        Job job = new Job("  Böse/../Datei ", "minecraft:overworld", JobArea.of(BlockPos.ZERO, BlockPos.ZERO), new JobSnapshot(odd, 99, -5, Double.NaN, false),
                List.of(), 0L);
        assertEquals("BöseDatei", job.name());
        assertEquals(0, job.snapshot().data().length);
        assertEquals(0, job.snapshot().amount());
        JobEntry entry = new JobEntry(UUID.randomUUID(), "x".repeat(40), 5000, -3, Float.NaN, -1.0F, 0L, 99);
        assertEquals(JobEntry.MAX_PLAYER_NAME, entry.name().length());
        assertEquals(JobScore.MAX, entry.score());
        assertEquals(0, entry.ticks());
        assertEquals(0.0F, entry.coverage());
        assertEquals(0.0F, entry.water());
        assertEquals(CleaningSpeed.MAX, entry.speed());
    }

    @Test
    void oldEntriesWithoutSpeedCountAsReferenceTempo() {
        JobEntry flown = new JobEntry(UUID.fromString("00000000-0000-0000-0000-0000000000aa"), "Lard_Tom", 812, 1660, 0.95F, 20.0F, 1L, -2);
        JsonObject old = JobEntry.CODEC.encodeStart(JsonOps.INSTANCE, flown).getOrThrow().getAsJsonObject();
        assertEquals(-2, old.get("speed").getAsInt());
        old.remove("speed");
        JobEntry entry = JobEntry.CODEC.parse(JsonOps.INSTANCE, old).getOrThrow();
        assertEquals(CleaningSpeed.REFERENCE, entry.speed());
        assertEquals(812, entry.score());
    }

    @Test
    void storeLimitsAndKeys() {
        JobStore store = new JobStore();
        for (int i = 0; i < JobStore.MAX_JOBS; i++) {
            store.put(new Job("Auftrag " + i, "minecraft:overworld", JobArea.of(BlockPos.ZERO, BlockPos.ZERO), new JobSnapshot(new long[0], 0, 0, 0.0, false),
                    List.of(), 0L));
        }
        assertTrue(store.full());
        assertEquals("Auftrag 7", store.find("AUFTRAG 7").name());
        store.remove("auftrag 7");
        assertEquals(JobStore.MAX_JOBS - 1, store.size());
    }
}
