package com.pockyl.handson_fishing.mixin.client;

import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.pockyl.handson_fishing.client.rod.FrameMatrices;

/**
 * 1.21.11 line: keeps the frame's projections for the rod's tip and the unhooking hand, and when the world is drawn for the camera
 * ({@link FrameMatrices}).
 */
@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
    @Inject(method = "renderLevel", at = @At("HEAD"))
    private void handsonFishing$levelStarts(CallbackInfo info) {
        FrameMatrices.levelPass(true);
    }

    @Inject(method = "renderLevel", at = @At("RETURN"))
    private void handsonFishing$levelEnds(CallbackInfo info) {
        FrameMatrices.levelPass(false);
    }

    @ModifyArg(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/PerspectiveProjectionMatrixBuffer;"
            + "getBuffer(Lorg/joml/Matrix4f;)Lcom/mojang/blaze3d/buffers/GpuBufferSlice;"))
    private Matrix4f handsonFishing$level(Matrix4f projection) {
        FrameMatrices.level(projection);
        return projection;
    }

    @ModifyArg(method = "renderLevel", index = 2, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/CachedPerspectiveProjectionMatrixBuffer;getBuffer(IIF)Lcom/mojang/blaze3d/buffers/GpuBufferSlice;"))
    private float handsonFishing$hand(float fov) {
        FrameMatrices.handFov(fov);
        return fov;
    }
}
