package de.lardtom.washdown.dirt.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import de.lardtom.washdown.Washdown;
import de.lardtom.washdown.dirt.DirtFace;
import de.lardtom.washdown.dirt.DirtKind;
import de.lardtom.washdown.job.client.JobAreaRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public final class DirtRenderer {
    private static final @Nullable RenderType[] TYPES = new RenderType[DecalMesh.TEXTURES];
    private static long frames;
    private static long emitted;

    private DirtRenderer() {
    }

    public static Identifier texture(int index) {
        if (index == DecalMesh.FOAM) {
            return Washdown.id("textures/dirt/foam.png");
        }
        DirtKind kind = DecalMesh.textureKind(index);
        return Washdown.id("textures/dirt/" + kind.id() + "_" + DecalMesh.textureStage(index) + ".png");
    }

    private static RenderType type(int index) {
        RenderType type = TYPES[index];
        if (type == null) {
            type = RenderTypes.entityTranslucentCull(texture(index));
            TYPES[index] = type;
        }
        return type;
    }

    public static void submit(SubmitNodeCollector collector, PoseStack poseStack, LevelRenderState levelState) {
        submitDecals(collector, poseStack, levelState);
        Vec3 camera = levelState.cameraRenderState.pos;
        if (camera != null) {
            DirtHighlight.submit(collector, poseStack, camera);
            JobAreaRenderer.submit(collector, poseStack, camera);
        }
    }

    private static void submitDecals(SubmitNodeCollector collector, PoseStack poseStack, LevelRenderState levelState) {
        if (ClientDirt.isEmpty()) {
            return;
        }
        Vec3 camera = levelState.cameraRenderState.pos;
        Minecraft minecraft = Minecraft.getInstance();
        if (camera == null || minecraft.level == null) {
            return;
        }
        double range = (minecraft.options.getEffectiveRenderDistance() + 1) * 16.0;
        List<DecalMesh> visible = new ArrayList<>();
        for (DecalMesh mesh : ClientDirt.meshes()) {
            double dx = mesh.originX + 8.0 - camera.x;
            double dz = mesh.originZ + 8.0 - camera.z;
            if (dx * dx + dz * dz <= range * range) {
                visible.add(mesh);
            }
        }
        if (visible.isEmpty()) {
            return;
        }
        frames++;
        for (int texture = 0; texture < DecalMesh.TEXTURES; texture++) {
            int quads = 0;
            for (DecalMesh mesh : visible) {
                quads += mesh.quads(texture);
            }
            if (quads == 0) {
                continue;
            }
            emitted += quads;
            int index = texture;
            collector.submitCustomGeometry(poseStack, type(texture), (pose, buffer) -> {
                for (DecalMesh mesh : visible) {
                    emit(pose, buffer, mesh, index, camera);
                }
            });
        }
    }

    static void emit(PoseStack.Pose pose, VertexConsumer buffer, DecalMesh mesh, int texture, Vec3 camera) {
        int count = mesh.quads(texture);
        if (count == 0) {
            return;
        }
        float ox = (float) (mesh.originX - camera.x);
        float oy = (float) (mesh.originY - camera.y);
        float oz = (float) (mesh.originZ - camera.z);
        float[] v = mesh.vertices(texture);
        boolean foam = texture == DecalMesh.FOAM;
        for (int q = 0; q < count; q++) {
            int face = mesh.quadFace(texture, q);
            int light = mesh.light(face);
            Direction dir = mesh.direction(face);
            int color = foam ? foamColor(mesh.foam(face)) : 0xFFFFFFFF;
            int base = q * DecalMesh.FLOATS_PER_QUAD;
            for (int k = 0; k < 4; k++) {
                int o = base + k * DecalMesh.FLOATS_PER_VERTEX;
                buffer.addVertex(pose, ox + v[o], oy + v[o + 1], oz + v[o + 2]).setColor(color).setUv(v[o + 3], v[o + 4])
                        .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, dir.getStepX(), dir.getStepY(), dir.getStepZ());
            }
        }
    }

    static int foamColor(int foam) {
        int alpha = 20 + Math.round(235.0F * Math.clamp(foam, 0, DirtFace.MAX_FOAM) / DirtFace.MAX_FOAM);
        return alpha << 24 | 0xFFFFFF;
    }

    public static long frames() {
        return frames;
    }

    public static long emittedQuads() {
        return emitted;
    }
}
