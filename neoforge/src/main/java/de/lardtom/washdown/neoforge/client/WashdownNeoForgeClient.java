package de.lardtom.washdown.neoforge.client;

import de.lardtom.washdown.Washdown;
import de.lardtom.washdown.client.DroneClientSync;
import de.lardtom.washdown.client.DroneControl;
import de.lardtom.washdown.client.RemoteTooltip;
import de.lardtom.washdown.client.WashdownKeys;
import de.lardtom.washdown.client.hud.DroneHud;
import de.lardtom.washdown.client.osd.WashdownConfigTab;
import de.lardtom.washdown.client.render.DroneRenderer;
import de.lardtom.washdown.neoforge.dirt.DirtNeoForgeClient;
import de.lardtom.washdown.net.DroneStateS2C;
import de.lardtom.washdown.registry.WashdownEntities;
import de.lardtom.washdown.water.WaterRegistry;
import de.lardtom.washdown.water.client.WaterClient;
import de.lardtom.washdown.water.client.WaterParticle;
import de.lardtom.washdown.neoforge.job.JobNeoForgeClient;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

@Mod(value = Washdown.MOD_ID, dist = Dist.CLIENT)
public final class WashdownNeoForgeClient {
    public WashdownNeoForgeClient(IEventBus modBus, ModContainer container) {
        WashdownConfigTab.register();
        modBus.addListener(RegisterKeyMappingsEvent.class, event -> {
            KeyMapping.Category category = new KeyMapping.Category(WashdownKeys.CATEGORY);
            event.registerCategory(category);
            WashdownKeys.create(category).forEach(event::register);
        });
        modBus.addListener(EntityRenderersEvent.RegisterRenderers.class, event -> event.registerEntityRenderer(WashdownEntities.wd4(), DroneRenderer::new));
        modBus.addListener(RegisterGuiLayersEvent.class, event -> event.registerAbove(VanillaGuiLayers.HOTBAR, DroneHud.ID, DroneHud::render));
        modBus.addListener(RegisterClientPayloadHandlersEvent.class, event -> event.register(DroneStateS2C.TYPE,
                (payload, context) -> DroneClientSync.onState(payload)));
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Pre.class, event -> DroneControl.preTick(Minecraft.getInstance()));
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> DroneControl.clientTick(Minecraft.getInstance()));
        modBus.addListener(RegisterParticleProvidersEvent.class, event -> {
            event.registerSpriteSet(WaterRegistry.spray(), WaterParticle.SprayProvider::new);
            event.registerSpriteSet(WaterRegistry.splash(), WaterParticle.SplashProvider::new);
            event.registerSpriteSet(WaterRegistry.drip(), WaterParticle.DripProvider::new);
        });
        WaterClient.init();
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> WaterClient.tick(Minecraft.getInstance()));
        NeoForge.EVENT_BUS.addListener(ItemTooltipEvent.class, event -> RemoteTooltip.append(event.getItemStack(), event.getToolTip()));
        DirtNeoForgeClient.init(modBus);
        JobNeoForgeClient.init(modBus);
    }
}
