package de.lardtom.washdown.job.net;

import de.lardtom.washdown.Washdown;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record JobHudS2C(int phase, int countdown, int ticks, int cover, int target, int limit, int score) implements CustomPacketPayload {
    public static final int NONE = 0;
    public static final int COUNTDOWN = 1;
    public static final int RUNNING = 2;
    public static final int ENDED = 3;
    public static final JobHudS2C CLEAR = new JobHudS2C(NONE, 0, 0, 0, 0, 0, 0);

    public static final Type<JobHudS2C> TYPE = new Type<>(Washdown.id("job_hud"));
    public static final StreamCodec<ByteBuf, JobHudS2C> CODEC = StreamCodec.of((buf, p) -> {
        ByteBufCodecs.VAR_INT.encode(buf, p.phase());
        ByteBufCodecs.VAR_INT.encode(buf, p.countdown());
        ByteBufCodecs.VAR_INT.encode(buf, p.ticks());
        ByteBufCodecs.VAR_INT.encode(buf, p.cover());
        ByteBufCodecs.VAR_INT.encode(buf, p.target());
        ByteBufCodecs.VAR_INT.encode(buf, p.limit());
        ByteBufCodecs.VAR_INT.encode(buf, p.score());
    }, buf -> new JobHudS2C(ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf),
            ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf)));

    public JobHudS2C {
        phase = Math.clamp(phase, NONE, ENDED);
        countdown = Math.max(0, countdown);
        ticks = Math.max(0, ticks);
        cover = Math.clamp(cover, 0, 1000);
        target = Math.clamp(target, 0, 100);
        limit = Math.max(0, limit);
        score = Math.max(0, score);
    }

    @Override
    public Type<JobHudS2C> type() {
        return TYPE;
    }
}
