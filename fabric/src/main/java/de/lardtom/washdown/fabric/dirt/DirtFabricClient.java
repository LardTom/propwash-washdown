package de.lardtom.washdown.fabric.dirt;

import de.lardtom.washdown.dirt.DirtRegistry;
import de.lardtom.washdown.dirt.client.ClientDirt;
import de.lardtom.washdown.dirt.client.ClumpRenderer;
import de.lardtom.washdown.dirt.client.DirtClient;
import de.lardtom.washdown.dirt.client.DirtRenderer;
import de.lardtom.washdown.dirt.net.DirtChunkS2C;
import de.lardtom.washdown.dirt.net.DirtDeltaS2C;
import de.lardtom.washdown.dirt.net.DirtForgetS2C;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.renderer.entity.EntityRenderers;

public final class DirtFabricClient {
    private DirtFabricClient() {
    }

    public static void init() {
        DirtClient.init();
        EntityRenderers.register(DirtRegistry.clump(), ClumpRenderer::new);
        ClientPlayNetworking.registerGlobalReceiver(DirtChunkS2C.TYPE, (payload, context) -> ClientDirt.onChunk(payload));
        ClientPlayNetworking.registerGlobalReceiver(DirtDeltaS2C.TYPE, (payload, context) -> ClientDirt.onDelta(payload));
        ClientPlayNetworking.registerGlobalReceiver(DirtForgetS2C.TYPE, (payload, context) -> ClientDirt.onForget(payload));
        ClientTickEvents.END_CLIENT_TICK.register(ClientDirt::tick);
        LevelRenderEvents.BEFORE_GIZMOS.register(context -> DirtRenderer.submit(context.submitNodeCollector(), context.poseStack(), context.levelState()));
    }
}
