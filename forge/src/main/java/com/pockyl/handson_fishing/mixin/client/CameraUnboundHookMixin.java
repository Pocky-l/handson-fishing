package com.pockyl.handson_fishing.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/** Camera Unbound, optional: the classes that read the player's hook, which {@code FishingMixins} turns to our float's stand-in. */
@Pseudo
@Mixin(targets = {
        "dev.saipzz.lumevalecamera.CameraController",
        "dev.saipzz.lumevalecamera.ItemEffects",
        "dev.saipzz.lumevalecamera.PresentationDirector",
        "dev.saipzz.lumevalecamera.VehicleMotion"
}, remap = false)
abstract class CameraUnboundHookMixin {
}
