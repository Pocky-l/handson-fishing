package com.pockyl.handson_fishing.mixin.client;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.pockyl.handson_fishing.client.journal.VrJournal;
import com.pockyl.handson_fishing.client.vr.RodHandling;

/** The use button does nothing with a rod in a tracked hand (VR), its line in or out: the hands work it ({@link RodHandling}). */
@Mixin(MultiPlayerGameMode.class)
abstract class MultiPlayerGameModeMixin {
    @Inject(method = "useItem", at = @At("HEAD"), cancellable = true)
    private void handsonFishing$handsWork(Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResult> callback) {
        if (VrJournal.onUseItem(player, hand) || RodHandling.takesUse(player, hand)) {
            callback.setReturnValue(InteractionResult.CONSUME);
        }
    }
}
