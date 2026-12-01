package de.lardtom.washdown.water.net;

import de.lardtom.washdown.Washdown;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record PumpActionC2S(BlockPos pos, int action, int value) implements CustomPacketPayload {
    public static final int PRESSURE = 1;
    public static final int REFILL = 2;
    public static final int CONNECT = 3;
    public static final int DISCONNECT = 4;

    public static final Type<PumpActionC2S> TYPE = new Type<>(Washdown.id("water_pump_action"));
    public static final StreamCodec<ByteBuf, PumpActionC2S> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, PumpActionC2S::pos,
            ByteBufCodecs.VAR_INT, PumpActionC2S::action,
            ByteBufCodecs.VAR_INT, PumpActionC2S::value,
            PumpActionC2S::new);

    @Override
    public Type<PumpActionC2S> type() {
        return TYPE;
    }
}
