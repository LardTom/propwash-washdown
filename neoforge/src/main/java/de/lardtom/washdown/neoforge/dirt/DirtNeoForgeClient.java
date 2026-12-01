package de.lardtom.washdown.neoforge.dirt;

import de.lardtom.washdown.dirt.DirtRegistry;
import de.lardtom.washdown.dirt.client.ClientDirt;
import de.lardtom.washdown.dirt.client.ClumpRenderer;
import de.lardtom.washdown.dirt.client.DirtClient;
import de.lardtom.washdown.dirt.client.DirtRenderer;
import de.lardtom.washdown.dirt.net.DirtChunkS2C;
import de.lardtom.washdown.dirt.net.DirtDeltaS2C;
import de.lardtom.washdown.dirt.net.DirtForgetS2C;
import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;
import net.neoforged.neoforge.common.NeoForge;

public final class DirtNeoForgeClient {
    private DirtNeoForgeClient() {
    }

    public static void init(IEventBus modBus) {
        DirtClient.init();
        modBus.addListener(EntityRenderersEvent.RegisterRenderers.class, event -> event.registerEntityRenderer(DirtRegistry.clump(), ClumpRenderer::new));
        modBus.addListener(RegisterClientPayloadHandlersEvent.class, event -> {
            event.register(DirtChunkS2C.TYPE, (payload, context) -> ClientDirt.onChunk(payload));
            event.register(DirtDeltaS2C.TYPE, (payload, context) -> ClientDirt.onDelta(payload));
            event.register(DirtForgetS2C.TYPE, (payload, context) -> ClientDirt.onForget(payload));
        });
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> ClientDirt.tick(Minecraft.getInstance()));
        NeoForge.EVENT_BUS.addListener(SubmitCustomGeometryEvent.class, event -> DirtRenderer.submit(event.getSubmitNodeCollector(),
                event.getPoseStack(), event.getLevelRenderState()));
    }
}
