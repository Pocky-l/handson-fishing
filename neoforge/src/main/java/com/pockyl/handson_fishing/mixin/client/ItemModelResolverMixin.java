package com.pockyl.handson_fishing.mixin.client;

import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.pockyl.handson_fishing.client.FishLook;

/** 1.21.11 line: how big a stack is drawn here (a landed fish by its weight) goes into its render state as it is made. */
@Mixin(ItemModelResolver.class)
abstract class ItemModelResolverMixin {
    @Inject(method = "appendItemLayers", at = @At("HEAD"))
    private void handsonFishing$weighs(ItemStackRenderState state, ItemStack stack, ItemDisplayContext context, @Nullable Level level,
            @Nullable ItemOwner owner, int seed, CallbackInfo callback) {
        ((FishLook.Weighed) state).handsonFishing$scale(FishLook.itemScale(stack, context));
    }
}
