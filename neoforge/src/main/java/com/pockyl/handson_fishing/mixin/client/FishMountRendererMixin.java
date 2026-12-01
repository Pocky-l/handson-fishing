package com.pockyl.handson_fishing.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.teammetallurgy.aquaculture.client.renderer.entity.FishMountRenderer;
import com.teammetallurgy.aquaculture.client.renderer.entity.state.FishMountRenderState;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.pockyl.handson_fishing.client.FishLook;

/**
 * A fish on Aquaculture's mount is drawn at its weight's size, as in an item frame: scaled just before the mount hands the fish to
 * the entity renderer. 1.21.11 line: the scale was kept in the mount's render state ({@code FishingClient}).
 */
@Mixin(FishMountRenderer.class)
abstract class FishMountRendererMixin {
    @Inject(method = "renderFish", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/EntityRenderDispatcher;submit("
            + "Lnet/minecraft/client/renderer/entity/state/EntityRenderState;Lnet/minecraft/client/renderer/state/level/CameraRenderState;DDD"
            + "Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;)V"))
    private void handsonFishing$weighed(FishMountRenderState state, PoseStack pose, SubmitNodeCollector nodes, CameraRenderState camera,
            CallbackInfo callback) {
        Float scale = state.getRenderData(FishLook.MOUNT_SCALE);
        if (scale != null && scale != 1.0F) {
            pose.scale(scale, scale, scale);
        }
    }
}
