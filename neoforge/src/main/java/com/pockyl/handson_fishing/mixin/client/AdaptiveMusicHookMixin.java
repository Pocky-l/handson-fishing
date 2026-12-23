package com.pockyl.handson_fishing.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/** True Adaptive Music, optional: its fishing check reads the player's hook, which {@code FishingMixins} turns to our float's stand-in. */
@Pseudo
@Mixin(targets = "liltojustice.trueadaptivemusic.client.trigger.predicate.types.FishingPredicate", remap = false)
abstract class AdaptiveMusicHookMixin {
}
