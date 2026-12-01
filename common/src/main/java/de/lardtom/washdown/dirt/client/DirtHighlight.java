package de.lardtom.washdown.dirt.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import de.lardtom.propwash.compat.iris.client.IrisCompat;
import de.lardtom.washdown.Washdown;
import de.lardtom.washdown.client.WashdownKeys;
import de.lardtom.washdown.client.config.ClientSettings;
import de.lardtom.washdown.client.config.HighlightColor;
import de.lardtom.washdown.dirt.DirtFace;
import de.lardtom.washdown.dirt.FaceCells;
import de.lardtom.washdown.mixin.render.RenderTypeAccessor;
import net.minecraft.client.Camera;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.oit.OitPipelineSet;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Util;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

import java.util.Optional;

public final class DirtHighlight {
    public static final double RANGE = 64.0;
    public static final long DURATION_MS = 5000L;
    public static final long FADE_IN_MS = 150L;
    public static final long FADE_OUT_MS = 1500L;
    public static final long PULSE_MS = 600L;
    public static final float MAX_ALPHA = 1.0F;
    public static final float HIDDEN_SHARE = 0.55F;
    public static final float SURFACE_OFFSET = 0.012F;
    public static final Identifier FILL = Washdown.id("textures/misc/highlight_fill.png");
    public static final Identifier HATCH = Washdown.id("textures/misc/highlight_hatch.png");
    public static final Identifier DISSOLVE = Washdown.id("textures/misc/highlight_dissolve.png");
    private static final String IRIS_VISIBLE_PROGRAM = "EMISSIVE_ENTITIES";
    private static final String IRIS_PROGRAM = "ENTITIES_TRANSLUCENT";
    private static final String IRIS_SHADOW_PROGRAM = "SHADOW_ENTITIES";
    static final RenderPipeline VISIBLE_PIPELINE = pipeline("pipeline/dirt_highlight")
            .withBindGroupLayout(BindGroupLayouts.DISSOLVE_MASK_SAMPLER)
            .withShaderDefine("DISSOLVE")
            .withColorTargetState(ColorTargetState.DEFAULT)
            .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, true))
            .build();
    static final RenderPipeline HIDDEN_PIPELINE = pipeline("pipeline/dirt_highlight_hidden")
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withDepthStencilState(Optional.empty())
            .build();
    private static final Vector3f POSITION = new Vector3f();
    private static final Vector3f NORMAL = new Vector3f();
    private static final SubmitNodeCollector.CustomGeometryRenderer EMIT_VISIBLE = DirtHighlight::emitVisible;
    private static final SubmitNodeCollector.CustomGeometryRenderer EMIT_HIDDEN = DirtHighlight::emitHidden;

    private static @Nullable RenderType visibleType;
    private static @Nullable RenderType hiddenType;
    private static @Nullable RenderType frameType;
    private static @Nullable DecalMesh active;
    private static @Nullable DecalMesh shown;
    private static long start;
    private static int rgb = HighlightColor.DEFAULT.rgb();
    private static float dx;
    private static float dy;
    private static float dz;
    private static int visibleColor;
    private static int hiddenColor;
    private static long triggers;

    private DirtHighlight() {
    }

    public interface FaceSource {
        void forEach(FaceSink sink);
    }

    public interface FaceSink {
        void accept(BlockPos pos, Direction dir, FaceCells cells, DirtFace face);
    }

    private static RenderPipeline.Builder pipeline(String location) {
        return RenderPipeline.builder()
                .withLocation(Washdown.id(location))
                .withBindGroupLayout(BindGroupLayouts.GLOBALS)
                .withBindGroupLayout(BindGroupLayouts.PROJECTION)
                .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
                .withBindGroupLayout(BindGroupLayouts.FOG)
                .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
                .withVertexShader("core/entity")
                .withFragmentShader("core/entity")
                .withVertexBinding(0, DefaultVertexFormat.ENTITY)
                .withPrimitiveTopology(PrimitiveTopology.QUADS)
                .withShaderDefine("EMISSIVE")
                .withShaderDefine("NO_OVERLAY")
                .withShaderDefine("NO_CARDINAL_LIGHTING")
                .withCull(false);
    }

    private static OitPipelineSet hiddenOit() {
        return hiddenOit("washdown_dirt_highlight_hidden");
    }

    private static OitPipelineSet hiddenOit(String name) {
        return OitPipelineSet.builder(name, RenderPipeline.builder()
                        .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
                        .withBindGroupLayout(BindGroupLayouts.FOG)
                        .withBindGroupLayout(BindGroupLayouts.LIGHTING)
                        .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
                        .withVertexShader("core/entity")
                        .withFragmentShader("core/entity")
                        .withVertexBinding(0, DefaultVertexFormat.ENTITY)
                        .withPrimitiveTopology(PrimitiveTopology.QUADS)
                        .withShaderDefine("ALPHA_CUTOUT", 0.1F)
                        .withShaderDefine("EMISSIVE")
                        .withShaderDefine("NO_OVERLAY")
                        .withShaderDefine("NO_CARDINAL_LIGHTING")
                        .withCull(false))
                .withoutDepthTest()
                .build();
    }

    private static RenderType visibleType() {
        RenderType type = visibleType;
        if (type == null) {
            IrisCompat.assignPipeline(VISIBLE_PIPELINE, IRIS_VISIBLE_PROGRAM, IRIS_SHADOW_PROGRAM);
            type = RenderTypeAccessor.washdown$create("washdown_dirt_highlight", RenderSetup.builder(VISIBLE_PIPELINE)
                    .withTexture("Sampler0", FILL)
                    .withTexture("DissolveMaskSampler", DISSOLVE)
                    .createRenderSetup());
            visibleType = type;
        }
        return type;
    }

    public static RenderType frameType() {
        RenderType type = frameType;
        if (type == null) {
            IrisCompat.assignPipeline(HIDDEN_PIPELINE, IRIS_PROGRAM, IRIS_SHADOW_PROGRAM);
            type = RenderTypeAccessor.washdown$create("washdown_job_frame", RenderSetup.builder(HIDDEN_PIPELINE)
                    .setOitPipelines(hiddenOit("washdown_job_frame"))
                    .withTexture("Sampler0", FILL)
                    .createRenderSetup());
            frameType = type;
        }
        return type;
    }

    private static RenderType hiddenType() {
        RenderType type = hiddenType;
        if (type == null) {
            IrisCompat.assignPipeline(HIDDEN_PIPELINE, IRIS_PROGRAM, IRIS_SHADOW_PROGRAM);
            type = RenderTypeAccessor.washdown$create("washdown_dirt_highlight_hidden", RenderSetup.builder(HIDDEN_PIPELINE)
                    .setOitPipelines(hiddenOit())
                    .withTexture("Sampler0", HATCH)
                    .createRenderSetup());
            hiddenType = type;
        }
        return type;
    }

    public static DecalMesh build(FaceSource source, double cameraX, double cameraY, double cameraZ, double range) {
        DecalMesh.Builder builder = DecalMesh.builder((int) Math.floor(cameraX), (int) Math.floor(cameraY), (int) Math.floor(cameraZ));
        double limit = range * range;
        source.forEach((pos, dir, cells, face) -> {
            double fx = pos.getX() + 0.5 + dir.getStepX() * 0.5 - cameraX;
            double fy = pos.getY() + 0.5 + dir.getStepY() * 0.5 - cameraY;
            double fz = pos.getZ() + 0.5 + dir.getStepZ() * 0.5 - cameraZ;
            if (fx * fx + fy * fy + fz * fz <= limit) {
                builder.coverage(pos, dir, cells, face, SURFACE_OFFSET);
            }
        });
        return builder.build();
    }

    public static float envelope(long age) {
        if (age < 0L || age >= DURATION_MS) {
            return 0.0F;
        }
        if (age < FADE_IN_MS) {
            return age / (float) FADE_IN_MS;
        }
        if (age > DURATION_MS - FADE_OUT_MS) {
            return (DURATION_MS - age) / (float) FADE_OUT_MS;
        }
        return 1.0F;
    }

    public static float pulse(long age) {
        return 0.88F + 0.12F * (float) Math.cos(age * (2.0 * Math.PI / PULSE_MS));
    }

    public static void tick(Minecraft minecraft) {
        KeyMapping key = WashdownKeys.HIGHLIGHT;
        if (key == null) {
            return;
        }
        while (key.consumeClick()) {
            if (minecraft.hasShiftDown()) {
                cycleColor(minecraft);
            } else {
                trigger(minecraft);
            }
        }
    }

    public static int trigger(Minecraft minecraft) {
        Vec3 camera = cameraPosition(minecraft);
        if (camera == null) {
            return 0;
        }
        DecalMesh mesh = build(ClientDirt::forEachFace, camera.x, camera.y, camera.z, RANGE);
        rgb = ClientSettings.get().highlight().rgb();
        start = Util.getMillis();
        active = mesh.quads() > 0 ? mesh : null;
        triggers++;
        if (minecraft.player != null) {
            minecraft.player.sendOverlayMessage(mesh.faces() > 0 ? Component.translatable("washdown.highlight.shown", mesh.faces())
                    : Component.translatable("washdown.highlight.none", (int) RANGE));
        }
        return mesh.faces();
    }

    public static HighlightColor cycleColor(Minecraft minecraft) {
        HighlightColor next = ClientSettings.cycleHighlight();
        rgb = next.rgb();
        if (minecraft.player != null) {
            minecraft.player.sendOverlayMessage(Component.translatable("washdown.highlight.color_set",
                    Component.translatable(next.translationKey()).withColor(next.rgb())));
        }
        return next;
    }

    private static @Nullable Vec3 cameraPosition(Minecraft minecraft) {
        Camera camera = minecraft.gameRenderer.mainCamera();
        if (camera.isInitialized()) {
            return camera.position();
        }
        return minecraft.player == null ? null : minecraft.player.getEyePosition();
    }

    public static void clear() {
        active = null;
    }

    public static boolean visible() {
        return active != null && Util.getMillis() - start < DURATION_MS;
    }

    public static @Nullable DecalMesh mesh() {
        return active;
    }

    public static int rgb() {
        return rgb;
    }

    public static long age() {
        return Util.getMillis() - start;
    }

    public static long triggers() {
        return triggers;
    }

    public static void submit(SubmitNodeCollector collector, PoseStack poseStack, Vec3 camera) {
        DecalMesh mesh = active;
        if (mesh == null || IrisCompat.renderingShadowPass()) {
            return;
        }
        long age = Util.getMillis() - start;
        if (age >= DURATION_MS || age < 0L) {
            active = null;
            return;
        }
        if (envelope(age) <= 0.01F) {
            return;
        }
        prepare(mesh, camera.x, camera.y, camera.z, age);
        collector.submitCustomGeometry(poseStack, hiddenType(), EMIT_HIDDEN);
        collector.submitCustomGeometry(poseStack, visibleType(), EMIT_VISIBLE);
    }

    static void prepare(DecalMesh mesh, double cameraX, double cameraY, double cameraZ, long age) {
        dx = (float) (mesh.originX - cameraX);
        dy = (float) (mesh.originY - cameraY);
        dz = (float) (mesh.originZ - cameraZ);
        float envelope = envelope(age);
        float pulse = pulse(age);
        int r = Math.round((rgb >> 16 & 0xFF) * pulse);
        int g = Math.round((rgb >> 8 & 0xFF) * pulse);
        int b = Math.round((rgb & 0xFF) * pulse);
        visibleColor = Math.round(envelope * MAX_ALPHA * 255.0F) << 24 | r << 16 | g << 8 | b;
        hiddenColor = Math.round(envelope * HIDDEN_SHARE * 255.0F) << 24 | r << 16 | g << 8 | b;
        shown = mesh;
    }

    static int visibleColor() {
        return visibleColor;
    }

    static int hiddenColor() {
        return hiddenColor;
    }

    static void emitVisible(PoseStack.Pose pose, VertexConsumer buffer) {
        emit(pose, buffer, visibleColor);
    }

    static void emitHidden(PoseStack.Pose pose, VertexConsumer buffer) {
        emit(pose, buffer, hiddenColor);
    }

    private static void emit(PoseStack.Pose pose, VertexConsumer buffer, int argb) {
        DecalMesh mesh = shown;
        if (mesh == null) {
            return;
        }
        Matrix4f matrix = pose.pose();
        float[] v = mesh.vertices(DecalMesh.COVER);
        int count = mesh.quads(DecalMesh.COVER);
        for (int q = 0; q < count; q++) {
            Direction dir = mesh.direction(mesh.quadFace(DecalMesh.COVER, q));
            pose.transformNormal(dir.getStepX(), dir.getStepY(), dir.getStepZ(), NORMAL);
            int base = q * DecalMesh.FLOATS_PER_QUAD;
            for (int c = 0; c < 4; c++) {
                int o = base + c * DecalMesh.FLOATS_PER_VERTEX;
                matrix.transformPosition(v[o] + dx, v[o + 1] + dy, v[o + 2] + dz, POSITION);
                buffer.addVertex(POSITION.x, POSITION.y, POSITION.z).setColor(argb).setUv(v[o + 3], v[o + 4]).setOverlay(OverlayTexture.NO_OVERLAY)
                        .setLight(LightCoordsUtil.FULL_BRIGHT).setNormal(NORMAL.x, NORMAL.y, NORMAL.z);
            }
        }
    }
}
