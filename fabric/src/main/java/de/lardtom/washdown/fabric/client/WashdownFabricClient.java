package de.lardtom.washdown.fabric.client;

import de.lardtom.washdown.client.DroneClientSync;
import de.lardtom.washdown.client.DroneControl;
import de.lardtom.washdown.client.RemoteTooltip;
import de.lardtom.washdown.client.WashdownKeys;
import de.lardtom.washdown.client.hud.DroneHud;
import de.lardtom.washdown.client.osd.WashdownConfigTab;
import de.lardtom.washdown.client.render.DroneRenderer;
import de.lardtom.washdown.fabric.dirt.DirtFabricClient;
import de.lardtom.washdown.net.DroneStateS2C;
import de.lardtom.washdown.registry.WashdownEntities;
import de.lardtom.washdown.water.WaterRegistry;
import de.lardtom.washdown.water.client.WaterClient;
import de.lardtom.washdown.water.client.WaterParticle;
import de.lardtom.washdown.fabric.job.JobFabricClient;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.particle.v1.ParticleProviderRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.renderer.entity.EntityRenderers;

public final class WashdownFabricClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        WashdownKeys.create(KeyMapping.Category.register(WashdownKeys.CATEGORY)).forEach(KeyMappingHelper::registerKeyMapping);
        EntityRenderers.register(WashdownEntities.wd4(), DroneRenderer::new);
        HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR, DroneHud.ID, DroneHud::render);
        ClientTickEvents.START_CLIENT_TICK.register(DroneControl::preTick);
        ClientTickEvents.END_CLIENT_TICK.register(DroneControl::clientTick);
        ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> RemoteTooltip.append(stack, lines));
        ClientPlayNetworking.registerGlobalReceiver(DroneStateS2C.TYPE, (payload, context) -> DroneClientSync.onState(payload));
        ParticleProviderRegistry.getInstance().register(WaterRegistry.spray(), WaterParticle.SprayProvider::new);
        ParticleProviderRegistry.getInstance().register(WaterRegistry.splash(), WaterParticle.SplashProvider::new);
        ParticleProviderRegistry.getInstance().register(WaterRegistry.drip(), WaterParticle.DripProvider::new);
        WaterClient.init();
        ClientTickEvents.END_CLIENT_TICK.register(WaterClient::tick);
        WashdownConfigTab.register();
        DirtFabricClient.init();
        JobFabricClient.init();
    }
}
