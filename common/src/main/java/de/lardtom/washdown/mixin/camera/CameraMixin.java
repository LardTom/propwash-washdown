package de.lardtom.washdown.mixin.camera;

import de.lardtom.washdown.client.CameraView;
import de.lardtom.washdown.client.DroneCamera;
import de.lardtom.washdown.client.DroneControl;
import de.lardtom.washdown.drone.WashDrone;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow
    private Entity entity;

    @Shadow
    private boolean detached;

    @Shadow
    @Final
    private Quaternionf rotation;

    @Shadow
    @Final
    private Vector3f forwards;

    @Shadow
    @Final
    private Vector3f up;

    @Shadow
    @Final
    private Vector3f left;

    @Shadow
    private float xRot;

    @Shadow
    private float yRot;

    @Shadow
    private int matrixPropertiesDirty;

    @Shadow
    protected abstract void setPosition(Vec3 position);

    @Inject(method = "alignWithEntity", at = @At("TAIL"))
    private void washdown$droneView(float partialTicks, CallbackInfo ci) {
        if (this.entity == null || this.entity != Minecraft.getInstance().player) {
            return;
        }
        CameraView view = DroneControl.view();
        if (view == CameraView.EYES) {
            return;
        }
        WashDrone drone = DroneControl.linked();
        if (drone == null) {
            return;
        }
        this.detached = true;
        DroneCamera.Fpv fpv = DroneCamera.fpv(drone, partialTicks);
        this.setPosition(fpv.position());
        this.rotation.set(fpv.rotation());
        this.forwards.set(0.0F, 0.0F, -1.0F).rotate(this.rotation);
        this.up.set(0.0F, 1.0F, 0.0F).rotate(this.rotation);
        this.left.set(-1.0F, 0.0F, 0.0F).rotate(this.rotation);
        float horizontal = (float) Math.sqrt(this.forwards.x * this.forwards.x + this.forwards.z * this.forwards.z);
        this.yRot = (float) Math.toDegrees(Math.atan2(-this.forwards.x, this.forwards.z));
        this.xRot = (float) Math.toDegrees(-Math.atan2(this.forwards.y, horizontal));
        this.matrixPropertiesDirty |= 3;
    }
}
