package de.lardtom.washdown.dirt.net;

import de.lardtom.washdown.Washdown;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record CannonSettingsC2S(boolean offhand, int kind, int size, int amount) implements CustomPacketPayload {
    public static final Type<CannonSettingsC2S> TYPE = new Type<>(Washdown.id("dirt_cannon_settings"));
    public static final StreamCodec<ByteBuf, CannonSettingsC2S> CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, CannonSettingsC2S::offhand,
            ByteBufCodecs.VAR_INT, CannonSettingsC2S::kind,
            ByteBufCodecs.VAR_INT, CannonSettingsC2S::size,
            ByteBufCodecs.VAR_INT, CannonSettingsC2S::amount,
            CannonSettingsC2S::new);

    @Override
    public Type<CannonSettingsC2S> type() {
        return TYPE;
    }
}
