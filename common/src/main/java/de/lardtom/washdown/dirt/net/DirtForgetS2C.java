package de.lardtom.washdown.dirt.net;

import de.lardtom.washdown.Washdown;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record DirtForgetS2C(long[] chunks) implements CustomPacketPayload {
    public static final Type<DirtForgetS2C> TYPE = new Type<>(Washdown.id("dirt_forget"));
    public static final StreamCodec<ByteBuf, DirtForgetS2C> CODEC = StreamCodec.of((buf, payload) -> DirtPackets.writeLongs(buf, payload.chunks()),
            buf -> new DirtForgetS2C(DirtPackets.readLongs(buf, DirtPackets.MAX_CHUNKS)));

    @Override
    public Type<DirtForgetS2C> type() {
        return TYPE;
    }
}
