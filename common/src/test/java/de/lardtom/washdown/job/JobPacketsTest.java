package de.lardtom.washdown.job;

import de.lardtom.washdown.job.net.JobActionC2S;
import de.lardtom.washdown.job.net.JobDataS2C;
import de.lardtom.washdown.job.net.JobHudS2C;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.network.codec.ByteBufCodecs;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class JobPacketsTest {
    @Test
    void dataRoundTrip() {
        List<JobDataS2C.Line> board = List.of(new JobDataS2C.Line("Lard_Tom", 812, 1660, 953, -5));
        JobDataS2C data = new JobDataS2C(JobDataS2C.OVERVIEW, new JobDataS2C.Preview(5, 6, 1, 30, 7200, JobDataS2C.STATUS_OK), true,
                List.of(new JobDataS2C.Row("Fassade Süd", 5, 6, 1, 30, 7200, "", 3, board)));
        ByteBuf buf = Unpooled.buffer();
        JobDataS2C.CODEC.encode(buf, data);
        assertEquals(data, JobDataS2C.CODEC.decode(buf));
    }

    @Test
    void dataRejectsTooManyJobs() {
        ByteBuf buf = Unpooled.buffer();
        ByteBufCodecs.VAR_INT.encode(buf, JobDataS2C.OVERVIEW);
        for (int i = 0; i < 6; i++) {
            ByteBufCodecs.VAR_INT.encode(buf, 0);
        }
        buf.writeBoolean(false);
        ByteBufCodecs.VAR_INT.encode(buf, JobStore.MAX_JOBS + 1);
        assertThrows(IllegalArgumentException.class, () -> JobDataS2C.CODEC.decode(buf));
    }

    @Test
    void writerCapsJobsAndBoard() {
        List<JobDataS2C.Row> rows = new ArrayList<>();
        List<JobDataS2C.Line> lines = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            lines.add(new JobDataS2C.Line("p" + i, i, i, i, 4));
        }
        for (int i = 0; i < 80; i++) {
            rows.add(new JobDataS2C.Row("j" + i, 1, 1, 1, 1, 1, "", 0, lines));
        }
        ByteBuf buf = Unpooled.buffer();
        JobDataS2C.CODEC.encode(buf, new JobDataS2C(JobDataS2C.OVERVIEW, JobDataS2C.NO_PREVIEW, false, rows));
        JobDataS2C back = JobDataS2C.CODEC.decode(buf);
        assertEquals(JobStore.MAX_JOBS, back.jobs().size());
        assertEquals(JobEntry.BOARD_SIZE, back.jobs().getFirst().board().size());
    }

    @Test
    void actionNameIsBounded() {
        ByteBuf buf = Unpooled.buffer();
        ByteBufCodecs.VAR_INT.encode(buf, JobActionC2S.CREATE);
        ByteBufCodecs.STRING_UTF8.encode(buf, "x".repeat(JobActionC2S.MAX_NAME + 1));
        assertThrows(RuntimeException.class, () -> JobActionC2S.CODEC.decode(buf));
    }

    @Test
    void hudClampsValues() {
        JobHudS2C hud = new JobHudS2C(9, -5, -1, 5000, 400, -3, -7);
        assertEquals(JobHudS2C.ENDED, hud.phase());
        assertEquals(1000, hud.cover());
        assertEquals(100, hud.target());
        assertEquals(0, hud.countdown() + hud.ticks() + hud.limit() + hud.score());
        ByteBuf buf = Unpooled.buffer();
        JobHudS2C.CODEC.encode(buf, hud);
        assertEquals(hud, JobHudS2C.CODEC.decode(buf));
    }

    @Test
    void boardKeepsTheBestTen() {
        List<JobEntry> board = List.of();
        for (int i = 0; i < 15; i++) {
            board = JobEntry.insert(board, new JobEntry(UUID.randomUUID(), "p" + i, i * 10, 1000 - i, 1.0F, 10.0F, i, 4));
        }
        assertEquals(JobEntry.BOARD_SIZE, board.size());
        assertEquals(140, board.getFirst().score());
        assertEquals(50, board.getLast().score());
        List<JobEntry> tie = JobEntry.insert(board, new JobEntry(UUID.randomUUID(), "fast", 140, 10, 1.0F, 1.0F, 99L, 4));
        assertEquals("fast", tie.getFirst().name(), "gleiche Punkte: schneller zuerst");
    }
}
