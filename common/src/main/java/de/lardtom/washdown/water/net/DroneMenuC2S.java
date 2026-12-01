package de.lardtom.washdown.water.net;

import de.lardtom.washdown.Washdown;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record DroneMenuC2S(int entityId, int action, int value) implements CustomPacketPayload {
    public static final int NOZZLE = 1;
    public static final int ANGLE = 2;
    public static final int DISCONNECT = 3;
    public static final int PICK_UP = 4;

    public static final Type<DroneMenuC2S> TYPE = new Type<>(Washdown.id("water_drone_menu"));
    public static final StreamCodec<ByteBuf, DroneMenuC2S> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, DroneMenuC2S::entityId,
            ByteBufCodecs.VAR_INT, DroneMenuC2S::action,
            ByteBufCodecs.VAR_INT, DroneMenuC2S::value,
            DroneMenuC2S::new);

    @Override
    public Type<DroneMenuC2S> type() {
        return TYPE;
    }
}
