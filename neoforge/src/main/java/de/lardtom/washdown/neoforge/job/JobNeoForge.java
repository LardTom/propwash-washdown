package de.lardtom.washdown.neoforge.job;

import de.lardtom.washdown.Washdown;
import de.lardtom.washdown.job.JobCommands;
import de.lardtom.washdown.job.JobRegistry;
import de.lardtom.washdown.job.JobServer;
import de.lardtom.washdown.job.net.JobActionC2S;
import de.lardtom.washdown.job.net.JobDataS2C;
import de.lardtom.washdown.job.net.JobHudS2C;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.neoforged.neoforge.registries.RegisterEvent;

public final class JobNeoForge {
    private JobNeoForge() {
    }

    public static void init(IEventBus modBus) {
        JobRegistry.init();
        modBus.addListener(RegisterEvent.class, event -> event.register(Registries.ITEM, helper -> JobRegistry.registerItems(helper::register)));
        modBus.addListener(RegisterPayloadHandlersEvent.class, event -> {
            PayloadRegistrar registrar = event.registrar(Washdown.NETWORK_VERSION);
            registrar.playToClient(JobDataS2C.TYPE, JobDataS2C.CODEC);
            registrar.playToClient(JobHudS2C.TYPE, JobHudS2C.CODEC);
            registrar.playToServer(JobActionC2S.TYPE, JobActionC2S.CODEC, (payload, context) -> {
                if (context.player() instanceof ServerPlayer player) {
                    JobServer.onAction(player, payload);
                }
            });
        });
        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, event -> JobServer.tick(event.getServer()));
        NeoForge.EVENT_BUS.addListener(RegisterCommandsEvent.class, event -> JobCommands.register(event.getDispatcher()));
    }
}
