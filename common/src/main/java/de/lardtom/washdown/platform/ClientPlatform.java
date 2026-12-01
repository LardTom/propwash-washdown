package de.lardtom.washdown.platform;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public interface ClientPlatform {
    boolean sendToServer(CustomPacketPayload payload);
}
