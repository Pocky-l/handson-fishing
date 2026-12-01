package com.pockyl.handson_fishing.mixin.client;

import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.pockyl.handson_fishing.client.FishLook;

/**
 * A fish drawn many times its size (a giant at the hook, a giant's item on the ground) is culled by its own small box: drawn as
 * long as its grown body is in view and within the distance its size is seen from.
 */
@Mixin(EntityRenderer.class)
abstract class EntityRendererMixin {
    @Inject(method = "shouldRender", at = @At("RETURN"), cancellable = true)
    private void handsonFishing$grown(Entity entity, Frustum frustum, double x, double y, double z, float partialTicks,
            CallbackInfoReturnable<Boolean> callback) {
        if (!callback.getReturnValue() && FishLook.grownInView(entity, frustum, x, y, z)) {
            callback.setReturnValue(true);
        }
    }
}
