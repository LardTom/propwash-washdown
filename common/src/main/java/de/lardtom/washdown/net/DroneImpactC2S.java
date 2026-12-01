package de.lardtom.washdown.net;

import de.lardtom.washdown.Washdown;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record DroneImpactC2S(int entityId, float deltaV) implements CustomPacketPayload {
    public static final Type<DroneImpactC2S> TYPE = new Type<>(Washdown.id("drone_impact"));
    public static final StreamCodec<ByteBuf, DroneImpactC2S> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, DroneImpactC2S::entityId,
            ByteBufCodecs.FLOAT, DroneImpactC2S::deltaV,
            DroneImpactC2S::new);

    @Override
    public Type<DroneImpactC2S> type() {
        return TYPE;
    }
}
