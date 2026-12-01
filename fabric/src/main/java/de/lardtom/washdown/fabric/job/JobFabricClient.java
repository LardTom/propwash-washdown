package de.lardtom.washdown.fabric.job;

import de.lardtom.washdown.job.client.JobClient;
import de.lardtom.washdown.job.net.JobDataS2C;
import de.lardtom.washdown.job.net.JobHudS2C;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

public final class JobFabricClient {
    private JobFabricClient() {
    }

    public static void init() {
        ClientPlayNetworking.registerGlobalReceiver(JobDataS2C.TYPE, (payload, context) -> JobClient.onData(payload));
        ClientPlayNetworking.registerGlobalReceiver(JobHudS2C.TYPE, (payload, context) -> JobClient.onHud(payload));
        ClientTickEvents.END_CLIENT_TICK.register(JobClient::tick);
    }
}
