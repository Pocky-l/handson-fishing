package com.pockyl.handson_fishing.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.pockyl.handson_fishing.client.FishLook;
import com.pockyl.handson_fishing.client.rod.RodExtras;

/**
 * A rod's float, hook and line are drawn by code right after its model, in the model's own space (the display transform
 * applied), so they follow the rod in the hand, on the ground and in an item frame alike. No item renderer of the rods' own
 * is possible: they are other mods' items.
 */
@Mixin(ItemRenderer.class)
abstract class ItemRendererMixin {
    @Inject(method = "render", require = 0, at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;popPose()V"))
    private void handsonFishing$afterModel(ItemStack stack, ItemDisplayContext context, boolean leftHand, PoseStack pose,
            MultiBufferSource buffers, int light, int overlay, BakedModel model, CallbackInfo callback) {
        RodExtras.afterModel(stack, context, pose, buffers, light, overlay, model);
    }

    /**
     * A landed fish is drawn at its weight's size: scaled about the model's middle, after its display transform and before the
     * model is moved to its corner (the first translate of {@code render}).
     */
    @Inject(method = "render", require = 0, at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;translate(FFF)V",
            ordinal = 0))
    private void handsonFishing$weighs(ItemStack stack, ItemDisplayContext context, boolean leftHand, PoseStack pose,
            MultiBufferSource buffers, int light, int overlay, BakedModel model, CallbackInfo callback) {
        float scale = FishLook.itemScale(stack, context);
        if (scale != 1.0F) {
            pose.scale(scale, scale, scale);
        }
    }

    @Inject(method = "renderStatic(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;"
            + "Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;"
            + "Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/level/Level;III)V", require = 0, at = @At("HEAD"))
    private void handsonFishing$holder(@Nullable LivingEntity entity, ItemStack stack, ItemDisplayContext context, boolean leftHand,
            PoseStack pose, MultiBufferSource buffers, @Nullable Level level, int light, int overlay, int seed, CallbackInfo callback) {
        RodExtras.holder(entity);
    }

    @Inject(method = "renderStatic(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;"
            + "Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;"
            + "Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/level/Level;III)V", require = 0, at = @At("RETURN"))
    private void handsonFishing$noHolder(@Nullable LivingEntity entity, ItemStack stack, ItemDisplayContext context, boolean leftHand,
            PoseStack pose, MultiBufferSource buffers, @Nullable Level level, int light, int overlay, int seed, CallbackInfo callback) {
        RodExtras.holder(null);
    }
}
