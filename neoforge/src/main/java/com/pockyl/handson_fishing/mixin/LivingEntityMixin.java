package com.pockyl.handson_fishing.mixin;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.pockyl.handson_fishing.life.Attention;

/**
 * A living fish far from what players see works less ({@link Attention}): between its whole ticks it only coasts on, and out of
 * close sight it does not look for fish to nudge each tick.
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void handson_fishing$coast(CallbackInfo info) {
        if ((Object) this instanceof AbstractFish fish && !fish.level().isClientSide() && Attention.coasts(fish)) {
            info.cancel();
        }
    }

    @Inject(method = "pushEntities", at = @At("HEAD"), cancellable = true)
    private void handson_fishing$pushLess(CallbackInfo info) {
        if ((Object) this instanceof AbstractFish fish && !fish.level().isClientSide() && !Attention.pushes(fish)) {
            info.cancel();
        }
    }
}
