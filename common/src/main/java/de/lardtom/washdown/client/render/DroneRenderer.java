package de.lardtom.washdown.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import de.lardtom.washdown.Washdown;
import de.lardtom.washdown.client.CameraView;
import de.lardtom.washdown.client.DroneControl;
import de.lardtom.washdown.drone.WashDrone;
import de.lardtom.washdown.sim.FramePoint;
import de.lardtom.washdown.sim.RotorSpec;
import de.lardtom.washdown.sim.water.HoseChain;
import de.lardtom.washdown.water.DroneWater;
import de.lardtom.washdown.water.client.HoseGeometry;
import de.lardtom.washdown.water.client.JetRenderType;
import de.lardtom.washdown.water.client.JetStream;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.joml.Quaternionf;
import org.joml.Vector3d;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class DroneRenderer extends EntityRenderer<WashDrone, DroneRenderState> {
    private static final float MODEL_SCALE = 1.0F;
    private static final float BLUR_SPEED = 0.45F;
    private static final RenderType HOSE = RenderTypes.entitySolid(Washdown.id("textures/entity/hose.png"));

    private final ItemModelResolver items;
    private final Map<String, ItemStack> cache = new HashMap<>();
    private final Quaternionf spin = new Quaternionf();
    private final Vector3d node = new Vector3d();

    public DroneRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.items = context.getItemModelResolver();
        this.shadowRadius = 0.6F;
    }

    private ItemStack stack(String name) {
        return this.cache.computeIfAbsent(name, DroneRenderer::model);
    }

    private static ItemStack model(String name) {
        ItemStack stack = new ItemStack(Items.STICK);
        stack.set(DataComponents.ITEM_MODEL, Washdown.id("render/" + name));
        return stack;
    }

    @Override
    public DroneRenderState createRenderState() {
        return new DroneRenderState();
    }

    @Override
    protected AABB getBoundingBoxForCulling(WashDrone entity, float partialTicks) {
        AABB box = super.getBoundingBoxForCulling(entity, partialTicks).inflate(1.0);
        if (JetStream.spraying(entity)) {
            box = box.inflate(JetStream.MAX_REACH);
        }
        DroneWater water = entity.water();
        if (!water.attached()) {
            return box;
        }
        HoseChain hose = water.hose();
        double x0 = box.minX;
        double y0 = box.minY;
        double z0 = box.minZ;
        double x1 = box.maxX;
        double y1 = box.maxY;
        double z1 = box.maxZ;
        for (int i = 0; i < hose.nodes(); i++) {
            x0 = Math.min(x0, hose.x(i));
            y0 = Math.min(y0, hose.y(i));
            z0 = Math.min(z0, hose.z(i));
            x1 = Math.max(x1, hose.x(i));
            y1 = Math.max(y1, hose.y(i));
            z1 = Math.max(z1, hose.z(i));
        }
        return new AABB(x0, y0, z0, x1, y1, z1).inflate(0.1);
    }

    private void extractHose(WashDrone entity, DroneRenderState state, float partialTick) {
        state.hoseNodes = 0;
        DroneWater water = entity.water();
        if (!water.attached()) {
            return;
        }
        HoseChain hose = water.hose();
        int count = Math.min(DroneRenderState.MAX_HOSE, hose.nodes());
        for (int i = 0; i < count; i++) {
            hose.node(i, partialTick, this.node);
            if (i == count - 1) {
                FramePoint port = entity.sim().spec().hosePort();
                Quaterniond q = entity.renderOrientationD(partialTick);
                Vec3 p = entity.renderBodyPoint(port.x(), port.y() + entity.comHeight(), port.z(), q, partialTick);
                this.node.set(p.x, p.y, p.z);
            }
            state.hoseX[i] = (float) (this.node.x - state.x);
            state.hoseY[i] = (float) (this.node.y - state.y);
            state.hoseZ[i] = (float) (this.node.z - state.z);
            BlockPos pos = BlockPos.containing(this.node.x, this.node.y, this.node.z);
            state.hoseLight[i] = LightCoordsUtil.pack(entity.level().getBrightness(LightLayer.BLOCK, pos), entity.level().getBrightness(LightLayer.SKY, pos));
        }
        state.hoseNodes = count;
    }

    @Override
    public void extractRenderState(WashDrone entity, DroneRenderState state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        entity.renderOrientation(partialTick, state.orientation);
        state.comHeight = (float) entity.comHeight();
        state.ownFpv = DroneControl.view() == CameraView.FPV && DroneControl.linked() == entity;
        this.extractHose(entity, state, partialTick);
        JetStream.extract(entity, state.jet, partialTick, state.x, state.y, state.z);
        this.items.updateForTopItem(state.body, this.stack(DroneModels.BODY), ItemDisplayContext.NONE, entity.level(), null, entity.getId());
        this.items.updateForTopItem(state.lance, this.stack(DroneModels.LANCE), ItemDisplayContext.NONE, entity.level(), null, entity.getId());
        FramePoint pivot = entity.sim().spec().lancePivot();
        state.lancePivotY = (float) (pivot.y() + entity.comHeight());
        state.lancePivotZ = (float) pivot.z();
        state.lanceAngle = (float) Math.toRadians(entity.water().lance(partialTick));
        List<RotorSpec> rotors = entity.sim().spec().rotors();
        int count = Math.min(DroneRenderState.MAX_ROTORS, Math.min(rotors.size(), entity.rotorCount()));
        state.rotorCount = count;
        for (int i = 0; i < count; i++) {
            RotorSpec spec = rotors.get(i);
            boolean blur = entity.rotorSpeed(i) > BLUR_SPEED;
            ItemStack prop = this.stack(DroneModels.prop(spec.spin(), blur));
            this.items.updateForTopItem(state.rotors[i], prop, ItemDisplayContext.NONE, entity.level(), null, entity.getId());
            state.rotorX[i] = (float) spec.x();
            state.rotorY[i] = (float) spec.y();
            state.rotorZ[i] = (float) spec.z();
            state.rotorAngle[i] = entity.rotorAngle(i, partialTick);
        }
    }

    @Override
    public void submit(DroneRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        this.submitBody(state, poseStack, collector, state.lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor, state.ownFpv);
        if (state.jet.active) {
            JetStream.Shape jet = state.jet.copy();
            double cx = camera.pos.x - state.x;
            double cy = camera.pos.y - state.y;
            double cz = camera.pos.z - state.z;
            int light = state.lightCoords;
            collector.submitCustomGeometry(poseStack, JetRenderType.type(), (pose, buffer) -> JetStream.emit(jet, pose, buffer, cx, cy, cz, light));
        }
        if (state.hoseNodes > 1) {
            int n = state.hoseNodes;
            float[] xs = Arrays.copyOf(state.hoseX, n);
            float[] ys = Arrays.copyOf(state.hoseY, n);
            float[] zs = Arrays.copyOf(state.hoseZ, n);
            int[] lights = Arrays.copyOf(state.hoseLight, n);
            collector.submitCustomGeometry(poseStack, HOSE, (pose, buffer) -> HoseGeometry.build(pose, buffer, xs, ys, zs, lights, n));
        }
        super.submit(state, poseStack, collector, camera);
    }

    private void submitBody(DroneRenderState state, PoseStack poseStack, SubmitNodeCollector collector, int light, int overlay, int outline,
                            boolean lanceOnly) {
        poseStack.pushPose();
        poseStack.translate(0.0F, state.comHeight, 0.0F);
        poseStack.rotate(state.orientation);
        poseStack.translate(0.0F, -state.comHeight, 0.0F);
        if (!lanceOnly) {
            poseStack.pushPose();
            poseStack.scale(MODEL_SCALE, MODEL_SCALE, MODEL_SCALE);
            poseStack.translate(0.0F, 0.5F, 0.0F);
            state.body.submit(poseStack, collector, light, overlay, outline);
            poseStack.popPose();
        }
        poseStack.pushPose();
        poseStack.translate(0.0F, state.lancePivotY, state.lancePivotZ);
        poseStack.rotate(this.spin.rotationX(state.lanceAngle));
        poseStack.scale(MODEL_SCALE, MODEL_SCALE, MODEL_SCALE);
        poseStack.translate(0.0F, 0.5F, 0.0F);
        state.lance.submit(poseStack, collector, light, overlay, outline);
        poseStack.popPose();
        for (int i = 0; i < (lanceOnly ? 0 : state.rotorCount); i++) {
            poseStack.pushPose();
            poseStack.translate(state.rotorX[i], state.rotorY[i], state.rotorZ[i]);
            poseStack.rotate(this.spin.rotationY(state.rotorAngle[i]));
            poseStack.scale(MODEL_SCALE, MODEL_SCALE, MODEL_SCALE);
            poseStack.translate(0.0F, 0.5F, 0.0F);
            state.rotors[i].submit(poseStack, collector, light, overlay, outline);
            poseStack.popPose();
        }
        poseStack.popPose();
    }
}
