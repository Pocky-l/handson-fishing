package com.pockyl.handson_fishing.mixin.client;

import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Gives a press taken off a key back to it, for the game to do with it what it always does. */
@Mixin(KeyMapping.class)
public interface KeyMappingAccessor {
    @Accessor("clickCount")
    void handsonfishing$setClickCount(int count);
}
