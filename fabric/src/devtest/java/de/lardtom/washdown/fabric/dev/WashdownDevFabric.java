package de.lardtom.washdown.fabric.dev;

import de.lardtom.washdown.Washdown;
import de.lardtom.washdown.dev.Dev;
import de.lardtom.washdown.dev.server.ServerSmoke;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

public final class WashdownDevFabric implements ModInitializer {
    @Override
    public void onInitialize() {
        if (Dev.serverSmoke()) {
            ServerTickEvents.END_SERVER_TICK.register(ServerSmoke::tick);
            Washdown.LOG.info("[Washdown-Servertest] aktiv (Fabric)");
        }
    }
}
