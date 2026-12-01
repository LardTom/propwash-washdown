package de.lardtom.washdown.water.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.joml.Vector3f;

public final class HoseGeometry {
    public static final float RADIUS = 0.018F;
    public static final int SIDES = 6;
    public static final int SUBDIVISIONS = 3;
    public static final float TEXTURE_METERS = 0.5F;

    private HoseGeometry() {
    }

    public static float spline(float p0, float p1, float p2, float p3, float t) {
        float t2 = t * t;
        float t3 = t2 * t;
        return 0.5F * (2.0F * p1 + (-p0 + p2) * t + (2.0F * p0 - 5.0F * p1 + 4.0F * p2 - p3) * t2 + (-p0 + 3.0F * p1 - 3.0F * p2 + p3) * t3);
    }

    public static void build(PoseStack.Pose pose, VertexConsumer buffer, float[] xs, float[] ys, float[] zs, int[] lights, int count) {
        if (count < 2) {
            return;
        }
        int points = (count - 1) * SUBDIVISIONS + 1;
        float[] px = new float[points];
        float[] py = new float[points];
        float[] pz = new float[points];
        int[] pl = new int[points];
        for (int i = 0; i < count - 1; i++) {
            int a = Math.max(0, i - 1);
            int d = Math.min(count - 1, i + 2);
            for (int s = 0; s < SUBDIVISIONS; s++) {
                float t = s / (float) SUBDIVISIONS;
                int k = i * SUBDIVISIONS + s;
                px[k] = spline(xs[a], xs[i], xs[i + 1], xs[d], t);
                py[k] = spline(ys[a], ys[i], ys[i + 1], ys[d], t);
                pz[k] = spline(zs[a], zs[i], zs[i + 1], zs[d], t);
                pl[k] = t < 0.5F ? lights[i] : lights[i + 1];
            }
        }
        px[points - 1] = xs[count - 1];
        py[points - 1] = ys[count - 1];
        pz[points - 1] = zs[count - 1];
        pl[points - 1] = lights[count - 1];
        Vector3f dir = new Vector3f();
        Vector3f side = new Vector3f();
        Vector3f up = new Vector3f();
        Vector3f c0 = new Vector3f();
        Vector3f c1 = new Vector3f();
        float v = 0.0F;
        for (int k = 0; k < points - 1; k++) {
            dir.set(px[k + 1] - px[k], py[k + 1] - py[k], pz[k + 1] - pz[k]);
            float length = dir.length();
            if (length < 1.0e-5F) {
                continue;
            }
            dir.div(length);
            if (Math.abs(dir.y) > 0.9F) {
                side.set(1.0F, 0.0F, 0.0F);
            } else {
                side.set(0.0F, 1.0F, 0.0F);
            }
            dir.cross(side, side).normalize();
            dir.cross(side, up).normalize();
            float v1 = v + length / TEXTURE_METERS;
            for (int j = 0; j < SIDES; j++) {
                double a0 = Math.PI * 2.0 * j / SIDES;
                double a1 = Math.PI * 2.0 * (j + 1) / SIDES;
                c0.set(side).mul((float) Math.cos(a0)).sub(up.x * (float) Math.sin(a0), up.y * (float) Math.sin(a0), up.z * (float) Math.sin(a0));
                c1.set(side).mul((float) Math.cos(a1)).sub(up.x * (float) Math.sin(a1), up.y * (float) Math.sin(a1), up.z * (float) Math.sin(a1));
                float nx = c0.x + c1.x;
                float ny = c0.y + c1.y;
                float nz = c0.z + c1.z;
                float u0 = j / (float) SIDES;
                float u1 = (j + 1) / (float) SIDES;
                vertex(pose, buffer, px[k] + c0.x * RADIUS, py[k] + c0.y * RADIUS, pz[k] + c0.z * RADIUS, u0, v, pl[k], nx, ny, nz);
                vertex(pose, buffer, px[k + 1] + c0.x * RADIUS, py[k + 1] + c0.y * RADIUS, pz[k + 1] + c0.z * RADIUS, u0, v1, pl[k + 1], nx, ny, nz);
                vertex(pose, buffer, px[k + 1] + c1.x * RADIUS, py[k + 1] + c1.y * RADIUS, pz[k + 1] + c1.z * RADIUS, u1, v1, pl[k + 1], nx, ny, nz);
                vertex(pose, buffer, px[k] + c1.x * RADIUS, py[k] + c1.y * RADIUS, pz[k] + c1.z * RADIUS, u1, v, pl[k], nx, ny, nz);
            }
            v = v1;
        }
    }

    private static void vertex(PoseStack.Pose pose, VertexConsumer buffer, float x, float y, float z, float u, float v, int light, float nx, float ny,
                               float nz) {
        float n = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (n < 1.0e-6F) {
            n = 1.0F;
        }
        buffer.addVertex(pose, x, y, z).setColor(-1).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
                .setNormal(pose, nx / n, ny / n, nz / n);
    }
}
