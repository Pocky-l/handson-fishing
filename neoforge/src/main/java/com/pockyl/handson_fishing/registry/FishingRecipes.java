package com.pockyl.handson_fishing.registry;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.compat.NeptuniumCondition;
import com.pockyl.handson_fishing.rod.BlankRecipe;

/** The mod's own recipe types. */
public final class FishingRecipes {
    private static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS = DeferredRegister.create(BuiltInRegistries.RECIPE_SERIALIZER,
            HandsOnFishing.MOD_ID);

    /** A stronger blank at a crafting table ({@link BlankRecipe}). */
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<BlankRecipe>> BLANK = SERIALIZERS.register("blank",
            () -> new RecipeSerializer<>(BlankRecipe.CODEC, BlankRecipe.STREAM_CODEC));

    private static final DeferredRegister<MapCodec<? extends ICondition>> CONDITIONS = DeferredRegister.create(
            NeoForgeRegistries.Keys.CONDITION_CODECS, HandsOnFishing.MOD_ID);

    /** Aquaculture's neptunium is on ({@link NeptuniumCondition}). */
    public static final DeferredHolder<MapCodec<? extends ICondition>, MapCodec<NeptuniumCondition>> NEPTUNIUM = CONDITIONS.register(
            "neptunium", () -> NeptuniumCondition.CODEC);

    private FishingRecipes() {
    }

    public static void register(IEventBus modBus) {
        SERIALIZERS.register(modBus);
        CONDITIONS.register(modBus);
    }
}
