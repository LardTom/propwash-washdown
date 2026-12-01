package de.lardtom.washdown.neoforge.dev;

import de.lardtom.washdown.dev.Dev;
import de.lardtom.washdown.dev.client.ClientRunner;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

@Mod(value = WashdownDevNeoForge.MOD_ID, dist = Dist.CLIENT)
public final class WashdownDevNeoForgeClient {
    public WashdownDevNeoForgeClient() {
        if (Dev.clientTest()) {
            NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> ClientRunner.tick(Minecraft.getInstance()));
        }
    }
}
