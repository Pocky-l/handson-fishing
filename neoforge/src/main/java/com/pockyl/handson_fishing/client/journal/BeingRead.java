package com.pockyl.handson_fishing.client.journal;

import com.mojang.serialization.MapCodec;
import net.minecraft.client.core.registries.ClientRegistries;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.item.properties.conditional.ConditionalItemModelProperty;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.jetbrains.annotations.Nullable;

import com.pockyl.diegesis.api.client.DiegesisClient;
import com.pockyl.handson_fishing.HandsOnFishing;

/** Whether the journal is open before its reader: the condition its item model draws the open book by. */
public record BeingRead() implements ConditionalItemModelProperty {
    public static final MapCodec<BeingRead> MAP_CODEC = MapCodec.unit(new BeingRead());

    public static void register(IEventBus modBus) {
        // 26.4.1 line: the conditions of item models are a client registry.
        DeferredRegister<MapCodec<? extends ConditionalItemModelProperty>> conditions =
                DeferredRegister.create(ClientRegistries.CONDITIONAL_ITEM_MODEL_PROPERTY_TYPE, HandsOnFishing.MOD_ID);
        conditions.register("being_read", () -> MAP_CODEC);
        conditions.register(modBus);
    }

    @Override
    public boolean get(ItemStack stack, @Nullable ClientLevel level, @Nullable LivingEntity entity, int seed, ItemDisplayContext context) {
        return DiegesisClient.heldStation(stack).isPresent();
    }

    @Override
    public MapCodec<BeingRead> type() {
        return MAP_CODEC;
    }
}
