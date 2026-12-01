package de.lardtom.washdown.dirt.net;

import de.lardtom.washdown.Washdown;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record DirtChunkS2C(long chunk, boolean replace, long[] faces) implements CustomPacketPayload {
    public static final Type<DirtChunkS2C> TYPE = new Type<>(Washdown.id("dirt_chunk"));
    public static final StreamCodec<ByteBuf, DirtChunkS2C> CODEC = StreamCodec.of((buf, payload) -> {
        buf.writeLong(payload.chunk());
        buf.writeBoolean(payload.replace());
        DirtPackets.writeFaces(buf, payload.faces());
    }, buf -> new DirtChunkS2C(buf.readLong(), buf.readBoolean(), DirtPackets.readFaces(buf)));

    @Override
    public Type<DirtChunkS2C> type() {
        return TYPE;
    }
}
