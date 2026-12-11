package com.pockyl.handson_fishing.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/** Immersive Fishing, optional: the class that reads the player's hook, which {@code FishingMixins} turns to our float's stand-in. */
@Pseudo
@Mixin(targets = "dev.vitral.immersivefishing.Fishing", remap = false)
abstract class ImmersiveFishingHookMixin {
}
