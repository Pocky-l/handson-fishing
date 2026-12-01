package com.pockyl.handson_fishing.mixin.client;

import net.minecraft.client.renderer.item.ItemStackRenderState;
import org.spongepowered.asm.mixin.Mixin;

import com.pockyl.handson_fishing.client.FishLook;

/** 1.21.11 line: the size a stack is drawn at (a landed fish by its weight), kept with its render state. */
@Mixin(ItemStackRenderState.class)
abstract class ItemStackRenderStateMixin implements FishLook.Weighed {
    private float handsonFishing$scale = 1.0F;

    @Override
    public void handsonFishing$scale(float scale) {
        handsonFishing$scale = scale;
    }

    @Override
    public float handsonFishing$scale() {
        return handsonFishing$scale;
    }
}
