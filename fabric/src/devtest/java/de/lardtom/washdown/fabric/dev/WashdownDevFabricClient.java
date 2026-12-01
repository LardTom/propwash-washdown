package de.lardtom.washdown.fabric.dev;

import de.lardtom.washdown.dev.Dev;
import de.lardtom.washdown.dev.client.ClientRunner;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

public final class WashdownDevFabricClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        if (Dev.clientTest()) {
            ClientTickEvents.END_CLIENT_TICK.register(ClientRunner::tick);
        }
    }
}
