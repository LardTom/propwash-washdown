package de.lardtom.washdown.neoforge;

import de.lardtom.washdown.Washdown;
import de.lardtom.washdown.drone.DroneSync;
import de.lardtom.washdown.neoforge.dirt.DirtNeoForge;
import de.lardtom.washdown.net.DroneCommandC2S;
import de.lardtom.washdown.net.DroneImpactC2S;
import de.lardtom.washdown.net.DroneStateC2S;
import de.lardtom.washdown.net.DroneStateS2C;
import de.lardtom.washdown.registry.WashdownEntities;
import de.lardtom.washdown.registry.WashdownItems;
import de.lardtom.washdown.remote.RemoteServer;
import de.lardtom.washdown.water.WaterRegistry;
import de.lardtom.washdown.water.WaterServer;
import de.lardtom.washdown.water.net.CleanHitsC2S;
import de.lardtom.washdown.water.net.DroneMenuC2S;
import de.lardtom.washdown.water.net.PumpActionC2S;
import de.lardtom.washdown.neoforge.job.JobNeoForge;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.neoforged.neoforge.registries.RegisterEvent;

@Mod(Washdown.MOD_ID)
public final class WashdownNeoForge {
    public WashdownNeoForge(IEventBus modBus, ModContainer container) {
        Washdown.init();
        modBus.addListener(RegisterEvent.class, event -> {
            event.register(Registries.SOUND_EVENT, helper -> WaterRegistry.registerSounds(helper::register));
            event.register(Registries.PARTICLE_TYPE, helper -> WaterRegistry.registerParticles(helper::register));
            event.register(Registries.BLOCK, helper -> WaterRegistry.registerBlocks(helper::register));
            event.register(Registries.BLOCK_ENTITY_TYPE, helper -> WaterRegistry.registerBlockEntities(helper::register));
            event.register(Registries.ENTITY_TYPE, helper -> WashdownEntities.register(helper::register));
            event.register(Registries.ITEM, helper -> {
                WashdownItems.register(helper::register);
                WaterRegistry.registerItems(helper::register);
            });
        });
        modBus.addListener(RegisterPayloadHandlersEvent.class, event -> {
            PayloadRegistrar registrar = event.registrar(Washdown.NETWORK_VERSION);
            registrar.playToServer(DroneStateC2S.TYPE, DroneStateC2S.CODEC, (payload, context) -> {
                if (context.player() instanceof ServerPlayer player) {
                    DroneSync.onPilotState(player, payload);
                }
            });
            registrar.playToServer(DroneCommandC2S.TYPE, DroneCommandC2S.CODEC, (payload, context) -> {
                if (context.player() instanceof ServerPlayer player) {
                    DroneSync.onCommand(player, payload);
                }
            });
            registrar.playToServer(DroneImpactC2S.TYPE, DroneImpactC2S.CODEC, (payload, context) -> {
                if (context.player() instanceof ServerPlayer player) {
                    DroneSync.onImpact(player, payload);
                }
            });
            registrar.playToClient(DroneStateS2C.TYPE, DroneStateS2C.CODEC);
            registrar.playToServer(CleanHitsC2S.TYPE, CleanHitsC2S.CODEC, (payload, context) -> {
                if (context.player() instanceof ServerPlayer player) {
                    WaterServer.onHits(player, payload);
                }
            });
            registrar.playToServer(PumpActionC2S.TYPE, PumpActionC2S.CODEC, (payload, context) -> {
                if (context.player() instanceof ServerPlayer player) {
                    WaterServer.onPumpAction(player, payload);
                }
            });
            registrar.playToServer(DroneMenuC2S.TYPE, DroneMenuC2S.CODEC, (payload, context) -> {
                if (context.player() instanceof ServerPlayer player) {
                    WaterServer.onDroneMenu(player, payload);
                }
            });
        });
        NeoForge.EVENT_BUS.addListener(PlayerInteractEvent.RightClickItem.class, event -> {
            InteractionResult result = RemoteServer.onUse(event.getEntity(), event.getLevel(), event.getHand());
            if (result != InteractionResult.PASS) {
                event.setCanceled(true);
                event.setCancellationResult(result);
            }
        });
        DirtNeoForge.init(modBus);
        JobNeoForge.init(modBus);
    }
}
