package de.lardtom.washdown.neoforge.client;

import de.lardtom.washdown.platform.ClientPlatform;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

public final class NeoForgeClientPlatform implements ClientPlatform {
    @Override
    public boolean sendToServer(CustomPacketPayload payload) {
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        if (connection == null || !connection.hasChannel(payload)) {
            return false;
        }
        ClientPacketDistributor.sendToServer(payload);
        return true;
    }
}
