package de.lardtom.washdown.fabric.client;

import de.lardtom.washdown.platform.ClientPlatform;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public final class FabricClientPlatform implements ClientPlatform {
    @Override
    public boolean sendToServer(CustomPacketPayload payload) {
        if (!ClientPlayNetworking.canSend(payload.type())) {
            return false;
        }
        ClientPlayNetworking.send(payload);
        return true;
    }
}
