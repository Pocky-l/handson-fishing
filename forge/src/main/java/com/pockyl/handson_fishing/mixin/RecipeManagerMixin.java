package com.pockyl.handson_fishing.mixin;

import com.google.gson.JsonElement;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.crafting.RecipeManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.pockyl.handson_fishing.compat.LavaFishing;
import com.pockyl.handson_fishing.compat.Starcatcher;
import com.pockyl.handson_fishing.compat.Tide;

import java.util.Map;

/**
 * The recipes of Starcatcher's, Tide's and Lava Fishing's retired rods (and Tide's void hook) left out as they are read: their data packs
 * sort above ours, so a file of ours at their paths would not override them (vanilla's and Aquaculture's are overridden by our
 * files).
 */
@Mixin(RecipeManager.class)
public abstract class RecipeManagerMixin {
    @Inject(method = "apply(Ljava/util/Map;Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;)V",
            at = @At("HEAD"))
    private void handson_fishing$dropRetiredRods(Map<ResourceLocation, JsonElement> recipes, ResourceManager resources,
            ProfilerFiller profiler, CallbackInfo info) {
        Starcatcher.dropRodRecipes(recipes);
        Tide.dropRetiredRecipes(recipes);
        LavaFishing.dropRetiredRecipes(recipes);
    }
}
