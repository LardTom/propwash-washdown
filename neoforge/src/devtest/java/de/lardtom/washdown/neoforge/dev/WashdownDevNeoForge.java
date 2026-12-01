package de.lardtom.washdown.neoforge.dev;

import de.lardtom.washdown.Washdown;
import de.lardtom.washdown.dev.Dev;
import de.lardtom.washdown.dev.server.ServerSmoke;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@Mod(WashdownDevNeoForge.MOD_ID)
public final class WashdownDevNeoForge {
    public static final String MOD_ID = "washdown_devtest";

    public WashdownDevNeoForge() {
        if (Dev.serverSmoke()) {
            NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, event -> ServerSmoke.tick(event.getServer()));
            Washdown.LOG.info("[Washdown-Servertest] aktiv (NeoForge)");
        }
    }
}
