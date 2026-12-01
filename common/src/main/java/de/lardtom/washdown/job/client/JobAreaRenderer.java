package de.lardtom.washdown.job.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import de.lardtom.propwash.compat.iris.client.IrisCompat;
import de.lardtom.washdown.dirt.client.DirtHighlight;
import de.lardtom.washdown.job.JobArea;
import de.lardtom.washdown.job.JobMarkerItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class JobAreaRenderer {
    public static final int SET = 0xE6FFBB00;
    public static final int LIVE = 0x99FFBB00;
    public static final int TOO_BIG = 0xE6FF453A;
    private static final float BEAM = 0.03F;
    private static final float PAD = 0.01F;
    private static final int LIGHT = 0xF000F0;
    private static final float[] BOX = new float[6];

    private static @Nullable JobArea shown;
    private static int color;
    private static float ox;
    private static float oy;
    private static float oz;
    private static long frames;
    private static final SubmitNodeCollector.CustomGeometryRenderer EMIT = JobAreaRenderer::emit;

    private JobAreaRenderer() {
    }

    public record Frame(JobArea area, int color) {
    }

    public static @Nullable Frame frame(LocalPlayer player, @Nullable HitResult hit) {
        ItemStack stack = marker(player);
        if (stack.isEmpty()) {
            return null;
        }
        JobMarkerItem.Corners corners = JobMarkerItem.corners(stack);
        BlockPos a = corners.a();
        if (a == null || !player.level().dimension().identifier().toString().equals(corners.dimension())) {
            return null;
        }
        BlockPos b = corners.b();
        boolean live = b == null;
        if (live) {
            b = hit instanceof BlockHitResult block && block.getType() == HitResult.Type.BLOCK ? block.getBlockPos() : a;
        }
        JobArea area = JobArea.of(a, b);
        return new Frame(area, !area.withinLimit() ? TOO_BIG : live ? LIVE : SET);
    }

    private static ItemStack marker(LocalPlayer player) {
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack stack = player.getItemInHand(hand);
            if (stack.getItem() instanceof JobMarkerItem) {
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }

    public static void submit(SubmitNodeCollector collector, PoseStack poseStack, Vec3 camera) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || IrisCompat.renderingShadowPass()) {
            shown = null;
            return;
        }
        Frame frame = frame(player, minecraft.hitResult);
        shown = frame == null ? null : frame.area();
        if (frame == null) {
            return;
        }
        JobArea area = frame.area();
        color = frame.color();
        ox = (float) (area.min().getX() - camera.x);
        oy = (float) (area.min().getY() - camera.y);
        oz = (float) (area.min().getZ() - camera.z);
        BOX[0] = -PAD;
        BOX[1] = -PAD;
        BOX[2] = -PAD;
        BOX[3] = area.sizeX() + PAD;
        BOX[4] = area.sizeY() + PAD;
        BOX[5] = area.sizeZ() + PAD;
        frames++;
        collector.submitCustomGeometry(poseStack, DirtHighlight.frameType(), EMIT);
    }

    public static @Nullable JobArea shown() {
        return shown;
    }

    public static long frames() {
        return frames;
    }

    private static void emit(PoseStack.Pose pose, VertexConsumer buffer) {
        float x0 = ox + BOX[0];
        float y0 = oy + BOX[1];
        float z0 = oz + BOX[2];
        float x1 = ox + BOX[3];
        float y1 = oy + BOX[4];
        float z1 = oz + BOX[5];
        for (float y : new float[]{y0, y1}) {
            for (float z : new float[]{z0, z1}) {
                beam(pose, buffer, x0 - BEAM, y - BEAM, z - BEAM, x1 + BEAM, y + BEAM, z + BEAM);
            }
        }
        for (float x : new float[]{x0, x1}) {
            for (float z : new float[]{z0, z1}) {
                beam(pose, buffer, x - BEAM, y0 - BEAM, z - BEAM, x + BEAM, y1 + BEAM, z + BEAM);
            }
            for (float y : new float[]{y0, y1}) {
                beam(pose, buffer, x - BEAM, y - BEAM, z0 - BEAM, x + BEAM, y + BEAM, z1 + BEAM);
            }
        }
    }

    private static void beam(PoseStack.Pose pose, VertexConsumer buffer, float x0, float y0, float z0, float x1, float y1, float z1) {
        quad(pose, buffer, x0, y0, z0, x0, y1, z0, x0, y1, z1, x0, y0, z1, -1, 0, 0);
        quad(pose, buffer, x1, y0, z1, x1, y1, z1, x1, y1, z0, x1, y0, z0, 1, 0, 0);
        quad(pose, buffer, x0, y0, z0, x0, y0, z1, x1, y0, z1, x1, y0, z0, 0, -1, 0);
        quad(pose, buffer, x0, y1, z1, x0, y1, z0, x1, y1, z0, x1, y1, z1, 0, 1, 0);
        quad(pose, buffer, x1, y0, z0, x1, y1, z0, x0, y1, z0, x0, y0, z0, 0, 0, -1);
        quad(pose, buffer, x0, y0, z1, x0, y1, z1, x1, y1, z1, x1, y0, z1, 0, 0, 1);
    }

    private static void quad(PoseStack.Pose pose, VertexConsumer buffer, float ax, float ay, float az, float bx, float by, float bz, float cx, float cy,
                             float cz, float dx, float dy, float dz, float nx, float ny, float nz) {
        vertex(pose, buffer, ax, ay, az, 0.0F, 0.0F, nx, ny, nz);
        vertex(pose, buffer, bx, by, bz, 0.0F, 1.0F, nx, ny, nz);
        vertex(pose, buffer, cx, cy, cz, 1.0F, 1.0F, nx, ny, nz);
        vertex(pose, buffer, dx, dy, dz, 1.0F, 0.0F, nx, ny, nz);
    }

    private static void vertex(PoseStack.Pose pose, VertexConsumer buffer, float x, float y, float z, float u, float v, float nx, float ny, float nz) {
        buffer.addVertex(pose, x, y, z).setColor(color).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LIGHT).setNormal(pose, nx, ny, nz);
    }
}
