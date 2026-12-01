package de.lardtom.washdown.dirt.net;

import de.lardtom.washdown.Washdown;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record DirtDeltaS2C(long[] faces) implements CustomPacketPayload {
    public static final Type<DirtDeltaS2C> TYPE = new Type<>(Washdown.id("dirt_delta"));
    public static final StreamCodec<ByteBuf, DirtDeltaS2C> CODEC = StreamCodec.of((buf, payload) -> DirtPackets.writeFaces(buf, payload.faces()),
            buf -> new DirtDeltaS2C(DirtPackets.readFaces(buf)));

    @Override
    public Type<DirtDeltaS2C> type() {
        return TYPE;
    }
}
