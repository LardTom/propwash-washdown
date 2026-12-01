package de.lardtom.washdown.mixin.render;

import de.lardtom.washdown.client.CameraView;
import de.lardtom.washdown.client.DroneControl;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    @Inject(method = "renderItemInHand", at = @At("HEAD"), cancellable = true)
    private void washdown$hideHands(CallbackInfo ci) {
        if (DroneControl.view() != CameraView.EYES) {
            ci.cancel();
        }
    }
}
