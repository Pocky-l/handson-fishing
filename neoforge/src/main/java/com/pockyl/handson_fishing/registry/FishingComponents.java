package com.pockyl.handson_fishing.registry;

import com.mojang.serialization.Codec;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.item.component.ItemContainerContents;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import com.pockyl.handson_fishing.HandsOnFishing;

/**
 * 1.21.1 line: what our rod and our fish keep on their stacks: the blank's material, the reel, the lure and the four tackle
 * slots; a landed fish's weight. On 1.20.1 these are tags; here components, parts held as {@link ItemContainerContents}.
 */
public final class FishingComponents {
    private static final DeferredRegister.DataComponents COMPONENTS = DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE,
            HandsOnFishing.MOD_ID);

    /** The blank's material by its model name; wooden without it. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<String>> MATERIAL = COMPONENTS.registerComponentType(
            "rod_material", builder -> builder.persistent(Codec.STRING).networkSynchronized(ByteBufCodecs.STRING_UTF8));
    /** The reel on the rod, one stack. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<ItemContainerContents>> REEL = COMPONENTS.registerComponentType(
            "rod_reel", builder -> builder.persistent(ItemContainerContents.CODEC).networkSynchronized(ItemContainerContents.STREAM_CODEC)
                    .cacheEncoding());
    /** The lure clipped to the line's end, one stack. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<ItemContainerContents>> LURE = COMPONENTS.registerComponentType(
            "rod_lure", builder -> builder.persistent(ItemContainerContents.CODEC).networkSynchronized(ItemContainerContents.STREAM_CODEC)
                    .cacheEncoding());

    /** The rod's hook, bait, line and bobber ({@code RodTackle}). */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<ItemContainerContents>> TACKLE = COMPONENTS.registerComponentType(
            "rod_tackle", builder -> builder.persistent(ItemContainerContents.CODEC).networkSynchronized(ItemContainerContents.STREAM_CODEC)
                    .cacheEncoding());
    /** A landed fish's weight in pounds, to the hundredth ({@code Catches}); Aquaculture's own component gets it too. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Float>> FISH_WEIGHT = COMPONENTS.registerComponentType(
            "fish_weight", builder -> builder.persistent(Codec.FLOAT).networkSynchronized(ByteBufCodecs.FLOAT));

    private FishingComponents() {
    }

    public static void register(IEventBus modBus) {
        COMPONENTS.register(modBus);
    }
}
