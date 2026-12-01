package de.lardtom.washdown.fabric.dirt;

import de.lardtom.washdown.dirt.DirtCannonItem;
import de.lardtom.washdown.dirt.DirtCommands;
import de.lardtom.washdown.dirt.DirtRegistry;
import de.lardtom.washdown.dirt.DirtSync;
import de.lardtom.washdown.dirt.net.CannonSettingsC2S;
import de.lardtom.washdown.dirt.net.DirtChunkS2C;
import de.lardtom.washdown.dirt.net.DirtDeltaS2C;
import de.lardtom.washdown.dirt.net.DirtForgetS2C;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;

public final class DirtFabric {
    private DirtFabric() {
    }

    public static void init() {
        DirtRegistry.init();
        DirtRegistry.registerSounds((id, sound) -> Registry.register(BuiltInRegistries.SOUND_EVENT, id, sound));
        DirtRegistry.registerEntities((key, type) -> Registry.register(BuiltInRegistries.ENTITY_TYPE, key, type));
        DirtRegistry.registerItems((key, item) -> Registry.register(BuiltInRegistries.ITEM, key, item));
        PayloadTypeRegistry.clientboundPlay().register(DirtChunkS2C.TYPE, DirtChunkS2C.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(DirtDeltaS2C.TYPE, DirtDeltaS2C.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(DirtForgetS2C.TYPE, DirtForgetS2C.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(CannonSettingsC2S.TYPE, CannonSettingsC2S.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(CannonSettingsC2S.TYPE, (payload, context) -> DirtCannonItem.onSettings(context.player(), payload));
        ServerTickEvents.END_SERVER_TICK.register(DirtSync::tick);
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> DirtCommands.register(dispatcher));
    }
}
