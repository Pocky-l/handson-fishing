package com.pockyl.handson_fishing.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.pockyl.handson_fishing.client.FishLook;

/**
 * A landed fish is drawn at its weight's size: scaled about the model's middle, after its display transform (1.21.11 line; the
 * 1.21.1 line does it in the item renderer).
 */
@Mixin(targets = "net.minecraft.client.renderer.item.ItemStackRenderState$LayerRenderState")
abstract class LayerRenderStateMixin {
    @Shadow
    @Final
    ItemStackRenderState this$0;

    // 26.x: the display transform is applied in applyTransform, before the layer's local transform.
    @Inject(method = "applyTransform", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/client/resources/model/cuboid/ItemTransform;apply(ZLcom/mojang/blaze3d/vertex/PoseStack$Pose;)V"))
    private void handsonFishing$weighs(PoseStack.Pose pose, CallbackInfo callback) {
        float scale = ((FishLook.Weighed) this$0).handsonFishing$scale();
        if (scale != 1.0F) {
            pose.translate(0.5F, 0.5F, 0.5F);
            pose.scale(scale, scale, scale);
            pose.translate(-0.5F, -0.5F, -0.5F);
        }
    }
}
