package com.pockyl.handson_fishing.mixin.client;

import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.pockyl.handson_fishing.client.rod.AnglerCamera;

/**
 * 26.x line: the camera works out the world's field of view and the hands' one after the other, and NeoForge's FOV event fires for
 * both; the hands' pass is marked so the angler's camera leaves it alone (the rod stays where it is held).
 */
@Mixin(Camera.class)
abstract class CameraMixin {
    @Inject(method = "calculateHudFov", at = @At("HEAD"))
    private void handsonFishing$hudFov(float partialTicks, CallbackInfoReturnable<Float> callback) {
        AnglerCamera.hudPass(true);
    }

    @Inject(method = "calculateHudFov", at = @At("RETURN"))
    private void handsonFishing$hudFovDone(float partialTicks, CallbackInfoReturnable<Float> callback) {
        AnglerCamera.hudPass(false);
    }
}
