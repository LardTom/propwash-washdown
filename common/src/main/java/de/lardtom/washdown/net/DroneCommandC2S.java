package de.lardtom.washdown.net;

import de.lardtom.washdown.Washdown;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record DroneCommandC2S(int entityId, int command) implements CustomPacketPayload {
    public static final int UNLINK = 1;

    public static final Type<DroneCommandC2S> TYPE = new Type<>(Washdown.id("drone_command"));
    public static final StreamCodec<ByteBuf, DroneCommandC2S> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, DroneCommandC2S::entityId,
            ByteBufCodecs.VAR_INT, DroneCommandC2S::command,
            DroneCommandC2S::new);

    @Override
    public Type<DroneCommandC2S> type() {
        return TYPE;
    }
}
