package de.lardtom.washdown.job.net;

import de.lardtom.washdown.Washdown;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record JobActionC2S(int action, String name) implements CustomPacketPayload {
    public static final int OPEN = 0;
    public static final int CREATE = 1;
    public static final int START = 2;
    public static final int STOP = 3;
    public static final int RESET = 4;
    public static final int DELETE = 5;
    public static final int SNAPSHOT = 6;
    public static final int CLEAR = 7;
    public static final int MAX_NAME = 64;

    public static final Type<JobActionC2S> TYPE = new Type<>(Washdown.id("job_action"));
    public static final StreamCodec<ByteBuf, JobActionC2S> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, JobActionC2S::action,
            ByteBufCodecs.stringUtf8(MAX_NAME), JobActionC2S::name,
            JobActionC2S::new);

    public JobActionC2S {
        name = name == null ? "" : name;
    }

    @Override
    public Type<JobActionC2S> type() {
        return TYPE;
    }
}
