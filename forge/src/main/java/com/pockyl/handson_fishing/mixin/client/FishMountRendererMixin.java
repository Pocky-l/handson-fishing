package com.pockyl.handson_fishing.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.teammetallurgy.aquaculture.client.renderer.entity.FishMountRenderer;
import com.teammetallurgy.aquaculture.entity.FishMountEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.pockyl.handson_fishing.client.FishLook;

/**
 * A mounted fish looks its weight, as it does in an item frame, so a big catch hung on the wall is big: Aquaculture draws the
 * mount's fish entity at one size; it is grown from where it sits on the board by its item's weight. {@code renderFish} is
 * Aquaculture's own method (not remapped); the call in it is the game's.
 */
@Mixin(FishMountRenderer.class)
abstract class FishMountRendererMixin {
    @Inject(method = "renderFish", remap = false, at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/client/renderer/entity/EntityRenderDispatcher;render(Lnet/minecraft/world/entity/Entity;DDDFF"
                    + "Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"))
    private void handsonFishing$weighed(FishMountEntity mount, PoseStack pose, MultiBufferSource buffers, int light, CallbackInfo callback) {
        float scale = FishLook.mountScale(mount.getDisplayedItem());
        if (scale != 1.0F) {
            pose.scale(scale, scale, scale);
        }
    }
}
