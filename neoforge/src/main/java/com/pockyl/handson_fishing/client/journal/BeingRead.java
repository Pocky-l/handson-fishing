package com.pockyl.handson_fishing.client.journal;

import com.mojang.serialization.MapCodec;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.item.properties.conditional.ConditionalItemModelProperty;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import com.pockyl.diegesis.api.client.DiegesisClient;

/** Whether the journal is open before its reader: the condition its item model draws the open book by. */
public record BeingRead() implements ConditionalItemModelProperty {
    public static final MapCodec<BeingRead> MAP_CODEC = MapCodec.unit(new BeingRead());

    @Override
    public boolean get(ItemStack stack, @Nullable ClientLevel level, @Nullable LivingEntity entity, int seed, ItemDisplayContext context) {
        return DiegesisClient.heldStation(stack).isPresent();
    }

    @Override
    public MapCodec<BeingRead> type() {
        return MAP_CODEC;
    }
}
