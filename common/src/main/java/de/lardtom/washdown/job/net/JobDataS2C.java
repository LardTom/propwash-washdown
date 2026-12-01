package de.lardtom.washdown.job.net;

import de.lardtom.washdown.Washdown;
import de.lardtom.washdown.job.JobEntry;
import de.lardtom.washdown.job.JobNames;
import de.lardtom.washdown.job.JobStore;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.ArrayList;
import java.util.List;

public record JobDataS2C(int mode, Preview preview, boolean manage, List<Row> jobs) implements CustomPacketPayload {
    public static final int OVERVIEW = 0;
    public static final int CREATE = 1;
    public static final int REFRESH = 2;
    public static final int STATUS_OK = 0;
    public static final int STATUS_NO_CORNERS = 1;
    public static final int STATUS_TOO_BIG = 2;
    public static final int STATUS_TOO_MANY_FACES = 3;
    public static final int STATUS_OTHER_DIMENSION = 4;
    public static final Preview NO_PREVIEW = new Preview(0, 0, 0, 0, 0, STATUS_NO_CORNERS);

    public record Preview(int sizeX, int sizeY, int sizeZ, int faces, int amount, int status) {
    }

    public record Line(String name, int score, int ticks, int cover, int speed) {
    }

    public record Row(String name, int sizeX, int sizeY, int sizeZ, int faces, int amount, String pilot, int distance, List<Line> board) {
    }

    public static final Type<JobDataS2C> TYPE = new Type<>(Washdown.id("job_data"));
    public static final StreamCodec<ByteBuf, JobDataS2C> CODEC = StreamCodec.of(JobDataS2C::write, JobDataS2C::read);
    private static final StreamCodec<ByteBuf, String> NAME = ByteBufCodecs.stringUtf8(JobNames.MAX_LENGTH);
    private static final StreamCodec<ByteBuf, String> PLAYER = ByteBufCodecs.stringUtf8(JobEntry.MAX_PLAYER_NAME);

    private static void write(ByteBuf buf, JobDataS2C p) {
        ByteBufCodecs.VAR_INT.encode(buf, p.mode());
        Preview v = p.preview();
        for (int value : new int[]{v.sizeX(), v.sizeY(), v.sizeZ(), v.faces(), v.amount(), v.status()}) {
            ByteBufCodecs.VAR_INT.encode(buf, value);
        }
        buf.writeBoolean(p.manage());
        List<Row> rows = p.jobs().size() > JobStore.MAX_JOBS ? p.jobs().subList(0, JobStore.MAX_JOBS) : p.jobs();
        ByteBufCodecs.VAR_INT.encode(buf, rows.size());
        for (Row row : rows) {
            NAME.encode(buf, row.name());
            for (int value : new int[]{row.sizeX(), row.sizeY(), row.sizeZ(), row.faces(), row.amount()}) {
                ByteBufCodecs.VAR_INT.encode(buf, value);
            }
            PLAYER.encode(buf, row.pilot());
            ByteBufCodecs.VAR_INT.encode(buf, row.distance());
            List<Line> board = row.board().size() > JobEntry.BOARD_SIZE ? row.board().subList(0, JobEntry.BOARD_SIZE) : row.board();
            ByteBufCodecs.VAR_INT.encode(buf, board.size());
            for (Line line : board) {
                PLAYER.encode(buf, line.name());
                ByteBufCodecs.VAR_INT.encode(buf, line.score());
                ByteBufCodecs.VAR_INT.encode(buf, line.ticks());
                ByteBufCodecs.VAR_INT.encode(buf, line.cover());
                ByteBufCodecs.VAR_INT.encode(buf, line.speed());
            }
        }
    }

    private static JobDataS2C read(ByteBuf buf) {
        int mode = ByteBufCodecs.VAR_INT.decode(buf);
        Preview preview = new Preview(ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf),
                ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf));
        boolean manage = buf.readBoolean();
        int count = ByteBufCodecs.VAR_INT.decode(buf);
        if (count < 0 || count > JobStore.MAX_JOBS) {
            throw new IllegalArgumentException("Zu viele Aufträge: " + count);
        }
        List<Row> rows = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            String name = NAME.decode(buf);
            int sx = ByteBufCodecs.VAR_INT.decode(buf);
            int sy = ByteBufCodecs.VAR_INT.decode(buf);
            int sz = ByteBufCodecs.VAR_INT.decode(buf);
            int faces = ByteBufCodecs.VAR_INT.decode(buf);
            int amount = ByteBufCodecs.VAR_INT.decode(buf);
            String pilot = PLAYER.decode(buf);
            int distance = ByteBufCodecs.VAR_INT.decode(buf);
            int lines = ByteBufCodecs.VAR_INT.decode(buf);
            if (lines < 0 || lines > JobEntry.BOARD_SIZE) {
                throw new IllegalArgumentException("Zu viele Einträge: " + lines);
            }
            List<Line> board = new ArrayList<>(lines);
            for (int j = 0; j < lines; j++) {
                board.add(new Line(PLAYER.decode(buf), ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf),
                        ByteBufCodecs.VAR_INT.decode(buf)));
            }
            rows.add(new Row(name, sx, sy, sz, faces, amount, pilot, distance, List.copyOf(board)));
        }
        return new JobDataS2C(mode, preview, manage, List.copyOf(rows));
    }

    @Override
    public Type<JobDataS2C> type() {
        return TYPE;
    }
}
