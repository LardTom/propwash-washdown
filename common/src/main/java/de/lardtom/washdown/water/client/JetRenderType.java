package de.lardtom.washdown.water.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import de.lardtom.propwash.compat.iris.client.IrisCompat;
import de.lardtom.washdown.Washdown;
import de.lardtom.washdown.mixin.render.RenderTypeAccessor;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.jspecify.annotations.Nullable;

public final class JetRenderType {
    public static final RenderPipeline PIPELINE = RenderPipeline.builder()
            .withLocation(Washdown.id("pipeline/jet"))
            .withBindGroupLayout(BindGroupLayouts.GLOBALS)
            .withBindGroupLayout(BindGroupLayouts.PROJECTION)
            .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
            .withBindGroupLayout(BindGroupLayouts.FOG)
            .withBindGroupLayout(BindGroupLayouts.LIGHTING)
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withBindGroupLayout(BindGroupLayouts.SAMPLER1)
            .withBindGroupLayout(BindGroupLayouts.SAMPLER2)
            .withVertexShader("core/entity")
            .withFragmentShader("core/entity")
            .withVertexBinding(0, DefaultVertexFormat.ENTITY)
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withShaderDefine("ALPHA_CUTOUT", 0.1F)
            .withShaderDefine("PER_FACE_LIGHTING")
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
            .withCull(false)
            .build();
    private static @Nullable RenderType type;
    private static long afterTerrain;

    private JetRenderType() {
    }

    public static synchronized RenderType type() {
        if (type == null) {
            IrisCompat.assignPipeline(PIPELINE, "ENTITIES_TRANSLUCENT", "SHADOW_ENTITIES");
            type = RenderTypeAccessor.washdown$create("washdown_jet", RenderSetup.builder(PIPELINE)
                    .setOitPipelines(RenderPipelines.OIT_ENTITY)
                    .withTexture("Sampler0", Washdown.id("textures/entity/jet.png"))
                    .useLightmap()
                    .useOverlay()
                    .sortOnUpload()
                    .createRenderSetup());
        }
        return type;
    }

    public static boolean drawsAfterTerrain(RenderType candidate) {
        return candidate != null && candidate == type;
    }

    public static void countAfterTerrain() {
        afterTerrain++;
    }

    public static long afterTerrain() {
        return afterTerrain;
    }
}
