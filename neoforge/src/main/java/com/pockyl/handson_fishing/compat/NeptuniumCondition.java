package com.pockyl.handson_fishing.compat;

import com.mojang.serialization.MapCodec;
import net.neoforged.neoforge.common.conditions.ICondition;

/**
 * {@code {"type": "handson_fishing:neptunium"}}: Aquaculture is in and its neptunium is on, as its own neptunium recipes ask. A
 * condition of ours, because Aquaculture's own one is unknown, and the recipe unreadable, while Aquaculture is out.
 */
public record NeptuniumCondition() implements ICondition {
    public static final MapCodec<NeptuniumCondition> CODEC = MapCodec.unit(NeptuniumCondition::new);

    @Override
    public boolean test(IContext context) {
        return Aquaculture.neptuniumEnabled();
    }

    @Override
    public MapCodec<? extends ICondition> codec() {
        return CODEC;
    }
}
