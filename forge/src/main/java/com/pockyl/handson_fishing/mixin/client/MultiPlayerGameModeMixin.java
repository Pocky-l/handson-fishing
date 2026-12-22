package com.pockyl.handson_fishing.mixin.client;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.pockyl.handson_fishing.client.vr.RodHandling;

/** The use button with a rod in a tracked hand (VR) holds its line and casts nothing: the swing does ({@link RodHandling}). */
@Mixin(MultiPlayerGameMode.class)
abstract class MultiPlayerGameModeMixin {
    @Inject(method = "useItem", at = @At("HEAD"), cancellable = true)
    private void handsonFishing$holdLine(Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResult> callback) {
        if (RodHandling.holdsLine(player, hand)) {
            callback.setReturnValue(InteractionResult.CONSUME);
        }
    }
}
