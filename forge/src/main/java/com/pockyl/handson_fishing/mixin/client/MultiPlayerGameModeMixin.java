package com.pockyl.handson_fishing.mixin.client;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.pockyl.handson_fishing.client.vr.RodHandling;

/** Lets the use button go a moment later with a rod in a tracked hand (VR): the cast is told first ({@link RodHandling}). */
@Mixin(MultiPlayerGameMode.class)
abstract class MultiPlayerGameModeMixin {
    @Inject(method = "releaseUsingItem", at = @At("HEAD"), cancellable = true)
    private void handsonFishing$castFirst(Player player, CallbackInfo callback) {
        if (RodHandling.keepsRelease(player)) {
            // The game asks again next tick, as long as the item is in use and the button up.
            callback.cancel();
        }
    }
}
