package de.lardtom.washdown.neoforge.job;

import de.lardtom.washdown.job.client.JobClient;
import de.lardtom.washdown.job.net.JobDataS2C;
import de.lardtom.washdown.job.net.JobHudS2C;
import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;
import net.neoforged.neoforge.common.NeoForge;

public final class JobNeoForgeClient {
    private JobNeoForgeClient() {
    }

    public static void init(IEventBus modBus) {
        modBus.addListener(RegisterClientPayloadHandlersEvent.class, event -> {
            event.register(JobDataS2C.TYPE, (payload, context) -> JobClient.onData(payload));
            event.register(JobHudS2C.TYPE, (payload, context) -> JobClient.onHud(payload));
        });
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> JobClient.tick(Minecraft.getInstance()));
    }
}
