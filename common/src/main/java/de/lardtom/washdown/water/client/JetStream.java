package de.lardtom.washdown.water.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import de.lardtom.washdown.Washdown;
import de.lardtom.washdown.drone.WashDrone;
import de.lardtom.washdown.sim.FramePoint;
import de.lardtom.washdown.sim.water.Nozzle;
import de.lardtom.washdown.water.DroneWater;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.joml.Quaterniond;
import org.joml.Vector3d;

public final class JetStream {
    public static final RenderType TYPE = RenderTypes.entityTranslucent(Washdown.id("textures/entity/jet.png"));
    public static final double MAX_REACH = 6.0;
    public static final double FULL_BAR = 70.0;
    public static final double MIN_ANGLE = 0.004;
    public static final int RAYS = 5;
    private static final int SEGMENTS = 12;
    private static final double STREAK = 0.6;
    private static final double FLOW = 7.0;
    private static final int WATER_RGB = 0xD9EEFF;
    private static final int FOAM_RGB = 0xFFFFFF;
    private static long frames;

    private JetStream() {
    }

    public static long frames() {
        return frames;
    }

    public static final class Shape {
        public boolean active;
        public final double[] origin = new double[3];
        public final double[][] dirs = new double[RAYS][3];
        public final double[] lengths = new double[RAYS];
        public final boolean[] hits = new boolean[RAYS];
        public int rays;
        public double reach;
        public double core;
        public double cone;
        public double spot;
        public double spread;
        public double strength;
        public boolean foam;
        public double flow;

        public Shape copy() {
            Shape out = new Shape();
            out.active = this.active;
            System.arraycopy(this.origin, 0, out.origin, 0, 3);
            for (int i = 0; i < RAYS; i++) {
                System.arraycopy(this.dirs[i], 0, out.dirs[i], 0, 3);
            }
            System.arraycopy(this.lengths, 0, out.lengths, 0, RAYS);
            System.arraycopy(this.hits, 0, out.hits, 0, RAYS);
            out.rays = this.rays;
            out.reach = this.reach;
            out.core = this.core;
            out.cone = this.cone;
            out.spot = this.spot;
            out.spread = this.spread;
            out.strength = this.strength;
            out.foam = this.foam;
            out.flow = this.flow;
            return out;
        }

        public Vec3 start(double x, double y, double z) {
            return new Vec3(this.origin[0] + x, this.origin[1] + y, this.origin[2] + z);
        }

        public Vec3 end(double x, double y, double z) {
            int c = this.rays / 2;
            double l = this.lengths[c];
            return new Vec3(this.origin[0] + x + this.dirs[c][0] * l, this.origin[1] + y + this.dirs[c][1] * l, this.origin[2] + z + this.dirs[c][2] * l);
        }
    }

    public static boolean spraying(WashDrone drone) {
        DroneWater water = drone.water();
        return water.attached() && water.valve().spraying() && water.valve().bar() > 0.5;
    }

    public static void extract(WashDrone drone, Shape shape, float partialTick, double ex, double ey, double ez) {
        shape.active = false;
        if (!spraying(drone)) {
            return;
        }
        DroneWater water = drone.water();
        Quaterniond q = drone.renderOrientationD(partialTick);
        float lance = water.lance(partialTick);
        FramePoint n = drone.sim().spec().nozzleAt(lance);
        Vec3 o = drone.renderBodyPoint(n.x(), n.y() + drone.comHeight(), n.z(), q, partialTick);
        double a = Math.toRadians(lance);
        Vector3d dir = q.transform(new Vector3d(0.0, Math.sin(a), -Math.cos(a))).normalize();
        Vector3d side = q.transform(new Vector3d(1.0, 0.0, 0.0));
        Vector3d up = new Vector3d(side).cross(dir).normalize();
        Nozzle nozzle = water.nozzle();
        double strength = Mth.clamp(water.valve().bar() / FULL_BAR, 0.2, 1.3);
        shape.strength = strength;
        shape.core = nozzle.breakup() * Math.min(1.0, strength);
        shape.reach = Mth.clamp(shape.core * 2.0 + 1.0, 2.5, MAX_REACH) * Math.min(1.0, 0.5 + 0.5 * strength);
        shape.cone = Math.tan(Math.toRadians(nozzle.coneDeg()));
        shape.spot = nozzle.spot();
        shape.spread = nozzle.spread();
        shape.foam = water.foam();
        long time = drone.level().getGameTime() % 24000L;
        shape.flow = ((time + partialTick) / 20.0 * FLOW / STREAK) % 1.0;
        shape.origin[0] = o.x - ex;
        shape.origin[1] = o.y - ey;
        shape.origin[2] = o.z - ez;
        double fan = Math.toRadians(nozzle.fanDeg());
        shape.rays = fan > 0.0 ? RAYS : 1;
        Level level = drone.level();
        Vector3d d = new Vector3d();
        for (int i = 0; i < shape.rays; i++) {
            double yaw = shape.rays == 1 ? 0.0 : fan * (2.0 * i / (shape.rays - 1) - 1.0);
            d.set(dir).rotateAxis(yaw, up.x, up.y, up.z);
            Vec3 to = o.add(d.x * shape.reach, d.y * shape.reach, d.z * shape.reach);
            BlockHitResult hit = level.clip(new ClipContext(o, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
            boolean blocked = hit.getType() == HitResult.Type.BLOCK;
            shape.hits[i] = blocked;
            shape.lengths[i] = blocked ? hit.getLocation().distanceTo(o) : shape.reach;
            shape.dirs[i][0] = d.x;
            shape.dirs[i][1] = d.y;
            shape.dirs[i][2] = d.z;
        }
        shape.active = true;
    }

    public static void emit(Shape shape, PoseStack.Pose pose, VertexConsumer buffer, double cx, double cy, double cz, int light) {
        if (!shape.active) {
            return;
        }
        frames++;
        int rgb = shape.foam ? FOAM_RGB : WATER_RGB;
        boolean fan = shape.rays > 1;
        if (fan) {
            sheet(shape, pose, buffer, rgb, light);
        }
        ribbon(shape, pose, buffer, cx, cy, cz, rgb, light, fan ? 0.45 : 1.0);
    }

    private static double width(Shape shape, double s) {
        return 2.0 * (shape.spot + shape.spread * Math.max(0.0, s - shape.core * 0.5)) + 2.0 * s * shape.cone;
    }

    static double alpha(Shape shape, double s, double physicalWidth) {
        double a = shape.foam ? 0.9 : 0.72;
        if (s > shape.core) {
            double t = Mth.clamp((s - shape.core) / Math.max(0.1, shape.reach - shape.core), 0.0, 1.0);
            a *= 1.0 - 0.7 * t;
        }
        a *= 0.55 + 0.45 * Math.min(1.0, shape.strength);
        a *= Mth.clamp(Math.sqrt(0.08 / Math.max(1.0e-3, physicalWidth)), 0.4, 1.0);
        return a;
    }

    private static void ribbon(Shape shape, PoseStack.Pose pose, VertexConsumer buffer, double cx, double cy, double cz, int rgb, int light, double gain) {
        int c = shape.rays / 2;
        double[] d = shape.dirs[c];
        double length = shape.lengths[c];
        double[] left = new double[3];
        double[] right = new double[3];
        double[] lastLeft = new double[3];
        double[] lastRight = new double[3];
        int lastColor = 0;
        double lastV = 0.0;
        for (int k = 0; k <= SEGMENTS; k++) {
            double s = length * k / SEGMENTS;
            double px = shape.origin[0] + d[0] * s;
            double py = shape.origin[1] + d[1] * s;
            double pz = shape.origin[2] + d[2] * s;
            double vx = px - cx;
            double vy = py - cy;
            double vz = pz - cz;
            double dist = Math.sqrt(vx * vx + vy * vy + vz * vz);
            double sx = d[1] * vz - d[2] * vy;
            double sy = d[2] * vx - d[0] * vz;
            double sz = d[0] * vy - d[1] * vx;
            double sl = Math.sqrt(sx * sx + sy * sy + sz * sz);
            if (sl < 1.0e-6) {
                sx = shape.dirs[0][2];
                sy = 0.0;
                sz = -shape.dirs[0][0];
                sl = Math.max(1.0e-6, Math.sqrt(sx * sx + sz * sz));
            }
            double physical = width(shape, s);
            double half = Math.max(physical, dist * MIN_ANGLE) * 0.5 / sl;
            left[0] = px - sx * half;
            left[1] = py - sy * half;
            left[2] = pz - sz * half;
            right[0] = px + sx * half;
            right[1] = py + sy * half;
            right[2] = pz + sz * half;
            int color = argb(alpha(shape, s, physical) * gain, rgb);
            double v = s / STREAK - shape.flow;
            if (k > 0) {
                vertex(pose, buffer, lastLeft, 0.0F, (float) lastV, lastColor, light);
                vertex(pose, buffer, lastRight, 1.0F, (float) lastV, lastColor, light);
                vertex(pose, buffer, right, 1.0F, (float) v, color, light);
                vertex(pose, buffer, left, 0.0F, (float) v, color, light);
            }
            System.arraycopy(left, 0, lastLeft, 0, 3);
            System.arraycopy(right, 0, lastRight, 0, 3);
            lastColor = color;
            lastV = v;
        }
    }

    private static void sheet(Shape shape, PoseStack.Pose pose, VertexConsumer buffer, int rgb, int light) {
        int steps = SEGMENTS / 2;
        double[] a0 = new double[3];
        double[] a1 = new double[3];
        double[] b0 = new double[3];
        double[] b1 = new double[3];
        for (int i = 0; i + 1 < shape.rays; i++) {
            float u0 = (float) i / (shape.rays - 1);
            float u1 = (float) (i + 1) / (shape.rays - 1);
            double edge0 = i == 0 ? 0.3 : 1.0;
            double edge1 = i + 1 == shape.rays - 1 ? 0.3 : 1.0;
            for (int k = 0; k < steps; k++) {
                double t0 = (double) k / steps;
                double t1 = (double) (k + 1) / steps;
                double s00 = shape.lengths[i] * t0;
                double s01 = shape.lengths[i] * t1;
                double s10 = shape.lengths[i + 1] * t0;
                double s11 = shape.lengths[i + 1] * t1;
                point(shape, i, s00, a0);
                point(shape, i, s01, a1);
                point(shape, i + 1, s10, b0);
                point(shape, i + 1, s11, b1);
                vertex(pose, buffer, a0, u0, (float) (s00 / STREAK - shape.flow), argb(alpha(shape, s00, 0.08) * 0.55 * edge0, rgb), light);
                vertex(pose, buffer, b0, u1, (float) (s10 / STREAK - shape.flow), argb(alpha(shape, s10, 0.08) * 0.55 * edge1, rgb), light);
                vertex(pose, buffer, b1, u1, (float) (s11 / STREAK - shape.flow), argb(alpha(shape, s11, 0.08) * 0.55 * edge1, rgb), light);
                vertex(pose, buffer, a1, u0, (float) (s01 / STREAK - shape.flow), argb(alpha(shape, s01, 0.08) * 0.55 * edge0, rgb), light);
            }
        }
    }

    private static void point(Shape shape, int ray, double s, double[] out) {
        out[0] = shape.origin[0] + shape.dirs[ray][0] * s;
        out[1] = shape.origin[1] + shape.dirs[ray][1] * s;
        out[2] = shape.origin[2] + shape.dirs[ray][2] * s;
    }

    private static int argb(double alpha, int rgb) {
        int a = Mth.clamp((int) Math.round(alpha * 255.0), 0, 255);
        return a << 24 | rgb;
    }

    private static void vertex(PoseStack.Pose pose, VertexConsumer buffer, double[] p, float u, float v, int color, int light) {
        buffer.addVertex(pose, (float) p[0], (float) p[1], (float) p[2]).setColor(color).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
                .setNormal(pose, 0.0F, 1.0F, 0.0F);
    }
}
