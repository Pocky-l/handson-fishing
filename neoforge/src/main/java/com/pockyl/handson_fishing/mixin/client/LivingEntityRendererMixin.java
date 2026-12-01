package com.pockyl.handson_fishing.mixin.client;

import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.AbstractFish;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.pockyl.handson_fishing.client.FishPose;

/** A living fish's tail beats and its body sways by how fast it swims, not by its age alone ({@link FishPose#bob}). */
@Mixin(LivingEntityRenderer.class)
abstract class LivingEntityRendererMixin {
    @Inject(method = "getBob", at = @At("HEAD"), cancellable = true)
    private void handsonFishing$beat(LivingEntity entity, float partial, CallbackInfoReturnable<Float> callback) {
        if (entity instanceof AbstractFish fish) {
            float bob = FishPose.bob(fish, partial);
            if (!Float.isNaN(bob)) {
                callback.setReturnValue(bob);
            }
        }
    }
}
