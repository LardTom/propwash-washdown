package de.lardtom.washdown.net;

import de.lardtom.washdown.Washdown;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record DroneStateC2S(DroneState state) implements CustomPacketPayload {
    public static final Type<DroneStateC2S> TYPE = new Type<>(Washdown.id("drone_pilot_state"));
    public static final StreamCodec<ByteBuf, DroneStateC2S> CODEC = StreamCodec.of((buf, payload) -> payload.state().write(buf),
            buf -> new DroneStateC2S(DroneState.read(buf)));

    @Override
    public Type<DroneStateC2S> type() {
        return TYPE;
    }
}
