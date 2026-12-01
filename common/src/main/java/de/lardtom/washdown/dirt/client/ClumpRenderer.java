package de.lardtom.washdown.dirt.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import de.lardtom.washdown.dirt.DirtClump;
import de.lardtom.washdown.dirt.DirtKind;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import org.joml.Quaternionf;

public class ClumpRenderer extends EntityRenderer<DirtClump, ClumpRenderer.State> {
    private static final int STAGE = DirtKind.STAGES - 1;
    private final Quaternionf spin = new Quaternionf();

    public ClumpRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.12F;
    }

    public static final class State extends EntityRenderState {
        DirtKind kind = DirtKind.DIRT;
        float size = 0.24F;
        float angle;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(DirtClump entity, State state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        state.kind = entity.kind();
        state.size = entity.size().clump();
        state.angle = (entity.tickCount + partialTick) * 0.35F + entity.getId() * 1.7F;
    }

    @Override
    public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        poseStack.pushPose();
        poseStack.translate(0.0F, 0.125F, 0.0F);
        poseStack.rotate(this.spin.rotationXYZ(state.angle, state.angle * 0.7F, state.angle * 0.4F));
        float half = state.size * 0.5F;
        int light = state.lightCoords;
        int texture = state.kind.code() * DirtKind.STAGES + STAGE;
        collector.submitCustomGeometry(poseStack, RenderTypes.entitySolid(DirtRenderer.texture(texture)), (pose, buffer) -> cube(pose, buffer, half, light));
        poseStack.popPose();
        super.submit(state, poseStack, collector, camera);
    }

    private static void cube(PoseStack.Pose pose, VertexConsumer buffer, float h, int light) {
        for (Direction dir : Direction.values()) {
            float nx = dir.getStepX();
            float ny = dir.getStepY();
            float nz = dir.getStepZ();
            float[][] corners = corners(dir, h);
            float[][] uv = {{0, 1}, {1, 1}, {1, 0}, {0, 0}};
            float tile = 1.0F / DecalMesh.TILE_BLOCKS;
            for (int k = 0; k < 4; k++) {
                buffer.addVertex(pose, corners[k][0], corners[k][1], corners[k][2]).setColor(0xFFC8C8C8).setUv(uv[k][0] * tile, uv[k][1] * tile)
                        .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
            }
        }
    }

    private static float[][] corners(Direction dir, float h) {
        return switch (dir) {
            case UP -> new float[][]{{-h, h, h}, {h, h, h}, {h, h, -h}, {-h, h, -h}};
            case DOWN -> new float[][]{{-h, -h, -h}, {h, -h, -h}, {h, -h, h}, {-h, -h, h}};
            case NORTH -> new float[][]{{h, -h, -h}, {-h, -h, -h}, {-h, h, -h}, {h, h, -h}};
            case SOUTH -> new float[][]{{-h, -h, h}, {h, -h, h}, {h, h, h}, {-h, h, h}};
            case WEST -> new float[][]{{-h, -h, -h}, {-h, -h, h}, {-h, h, h}, {-h, h, -h}};
            case EAST -> new float[][]{{h, -h, h}, {h, -h, -h}, {h, h, -h}, {h, h, h}};
        };
    }
}
