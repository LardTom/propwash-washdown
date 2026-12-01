package de.lardtom.washdown.fabric.job;

import de.lardtom.washdown.job.JobCommands;
import de.lardtom.washdown.job.JobRegistry;
import de.lardtom.washdown.job.JobServer;
import de.lardtom.washdown.job.net.JobActionC2S;
import de.lardtom.washdown.job.net.JobDataS2C;
import de.lardtom.washdown.job.net.JobHudS2C;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;

public final class JobFabric {
    private JobFabric() {
    }

    public static void init() {
        JobRegistry.init();
        JobRegistry.registerItems((key, item) -> Registry.register(BuiltInRegistries.ITEM, key, item));
        PayloadTypeRegistry.serverboundPlay().register(JobActionC2S.TYPE, JobActionC2S.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(JobDataS2C.TYPE, JobDataS2C.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(JobHudS2C.TYPE, JobHudS2C.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(JobActionC2S.TYPE, (payload, context) -> JobServer.onAction(context.player(), payload));
        ServerTickEvents.END_SERVER_TICK.register(JobServer::tick);
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> JobCommands.register(dispatcher));
    }
}
