package de.lardtom.washdown.fabric;

import de.lardtom.washdown.Washdown;
import de.lardtom.washdown.drone.DroneSync;
import de.lardtom.washdown.fabric.dirt.DirtFabric;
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
import de.lardtom.washdown.fabric.job.JobFabric;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;

public final class WashdownFabric implements ModInitializer {
    @Override
    public void onInitialize() {
        Washdown.init();
        WaterRegistry.registerSounds((key, sound) -> Registry.register(BuiltInRegistries.SOUND_EVENT, key, sound));
        WaterRegistry.registerParticles((key, type) -> Registry.register(BuiltInRegistries.PARTICLE_TYPE, key, type));
        WaterRegistry.registerBlocks((key, block) -> Registry.register(BuiltInRegistries.BLOCK, key, block));
        WaterRegistry.registerBlockEntities((key, type) -> Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, key, type));
        WashdownEntities.register((key, type) -> Registry.register(BuiltInRegistries.ENTITY_TYPE, key, type));
        WashdownItems.register((key, item) -> Registry.register(BuiltInRegistries.ITEM, key, item));
        WaterRegistry.registerItems((key, item) -> Registry.register(BuiltInRegistries.ITEM, key, item));
        PayloadTypeRegistry.serverboundPlay().register(DroneStateC2S.TYPE, DroneStateC2S.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(DroneCommandC2S.TYPE, DroneCommandC2S.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(DroneImpactC2S.TYPE, DroneImpactC2S.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(DroneStateS2C.TYPE, DroneStateS2C.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(CleanHitsC2S.TYPE, CleanHitsC2S.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(PumpActionC2S.TYPE, PumpActionC2S.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(DroneMenuC2S.TYPE, DroneMenuC2S.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(CleanHitsC2S.TYPE, (payload, context) -> WaterServer.onHits(context.player(), payload));
        ServerPlayNetworking.registerGlobalReceiver(PumpActionC2S.TYPE, (payload, context) -> WaterServer.onPumpAction(context.player(), payload));
        ServerPlayNetworking.registerGlobalReceiver(DroneMenuC2S.TYPE, (payload, context) -> WaterServer.onDroneMenu(context.player(), payload));
        ServerPlayNetworking.registerGlobalReceiver(DroneStateC2S.TYPE, (payload, context) -> DroneSync.onPilotState(context.player(), payload));
        ServerPlayNetworking.registerGlobalReceiver(DroneCommandC2S.TYPE, (payload, context) -> DroneSync.onCommand(context.player(), payload));
        ServerPlayNetworking.registerGlobalReceiver(DroneImpactC2S.TYPE, (payload, context) -> DroneSync.onImpact(context.player(), payload));
        UseItemCallback.EVENT.register(RemoteServer::onUse);
        DirtFabric.init();
        JobFabric.init();
    }
}
