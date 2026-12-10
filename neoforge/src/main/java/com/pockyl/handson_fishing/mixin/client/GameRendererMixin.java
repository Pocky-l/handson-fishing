package com.pockyl.handson_fishing.mixin.client;

import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.Projection;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.pockyl.handson_fishing.client.rod.FrameMatrices;

/**
 * 26.x line: keeps the frame's projections for the rod's tip and the unhooking hand, and when the world is drawn for the camera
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

    @ModifyArg(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/ProjectionMatrixBuffer;"
            + "getBuffer(Lorg/joml/Matrix4f;)Lcom/mojang/renderpearl/api/buffers/GpuBufferSlice;"))
    private Matrix4f handsonFishing$level(Matrix4f projection) {
        FrameMatrices.level(projection);
        return projection;
    }

    // 26.3 sets the hands' projection up in a method of its own, called from renderLevel; missed there, the first-person tip was
    // put through no projection at all and the line left the air beside the rod.
    @ModifyArg(method = "render3dHud", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/ProjectionMatrixBuffer;"
            + "getBuffer(Lnet/minecraft/client/renderer/Projection;)Lcom/mojang/renderpearl/api/buffers/GpuBufferSlice;"))
    private Projection handsonFishing$hand(Projection projection) {
        FrameMatrices.hand(projection.getMatrix(new Matrix4f()));
        return projection;
    }
}
