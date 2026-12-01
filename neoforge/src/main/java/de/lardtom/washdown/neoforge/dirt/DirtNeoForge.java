package de.lardtom.washdown.neoforge.dirt;

import de.lardtom.washdown.Washdown;
import de.lardtom.washdown.dirt.DirtCannonItem;
import de.lardtom.washdown.dirt.DirtCommands;
import de.lardtom.washdown.dirt.DirtRegistry;
import de.lardtom.washdown.dirt.DirtSync;
import de.lardtom.washdown.dirt.net.CannonSettingsC2S;
import de.lardtom.washdown.dirt.net.DirtChunkS2C;
import de.lardtom.washdown.dirt.net.DirtDeltaS2C;
import de.lardtom.washdown.dirt.net.DirtForgetS2C;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.neoforged.neoforge.registries.RegisterEvent;

public final class DirtNeoForge {
    private DirtNeoForge() {
    }

    public static void init(IEventBus modBus) {
        DirtRegistry.init();
        modBus.addListener(RegisterEvent.class, event -> {
            event.register(Registries.SOUND_EVENT, helper -> DirtRegistry.registerSounds(helper::register));
            event.register(Registries.ENTITY_TYPE, helper -> DirtRegistry.registerEntities(helper::register));
            event.register(Registries.ITEM, helper -> DirtRegistry.registerItems(helper::register));
        });
        modBus.addListener(RegisterPayloadHandlersEvent.class, event -> {
            PayloadRegistrar registrar = event.registrar(Washdown.NETWORK_VERSION);
            registrar.playToClient(DirtChunkS2C.TYPE, DirtChunkS2C.CODEC);
            registrar.playToClient(DirtDeltaS2C.TYPE, DirtDeltaS2C.CODEC);
            registrar.playToClient(DirtForgetS2C.TYPE, DirtForgetS2C.CODEC);
            registrar.playToServer(CannonSettingsC2S.TYPE, CannonSettingsC2S.CODEC, (payload, context) -> {
                if (context.player() instanceof ServerPlayer player) {
                    DirtCannonItem.onSettings(player, payload);
                }
            });
        });
        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, event -> DirtSync.tick(event.getServer()));
        NeoForge.EVENT_BUS.addListener(RegisterCommandsEvent.class, event -> DirtCommands.register(event.getDispatcher()));
    }
}
