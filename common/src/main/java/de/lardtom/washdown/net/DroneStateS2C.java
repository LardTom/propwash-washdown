package de.lardtom.washdown.net;

import de.lardtom.washdown.Washdown;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record DroneStateS2C(DroneState state, boolean reset) implements CustomPacketPayload {
    public static final Type<DroneStateS2C> TYPE = new Type<>(Washdown.id("drone_state"));
    public static final StreamCodec<ByteBuf, DroneStateS2C> CODEC = StreamCodec.of((buf, payload) -> {
        payload.state().write(buf);
        buf.writeBoolean(payload.reset());
    }, buf -> new DroneStateS2C(DroneState.read(buf), buf.readBoolean()));

    @Override
    public Type<DroneStateS2C> type() {
        return TYPE;
    }
}
