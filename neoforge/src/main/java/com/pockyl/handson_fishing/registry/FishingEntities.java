package com.pockyl.handson_fishing.registry;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.minecraft.core.registries.BuiltInRegistries;
import net.neoforged.neoforge.registries.DeferredHolder;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.tackle.TackleEntity;

/** The mod's entities. */
public final class FishingEntities {
    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES = DeferredRegister.create(BuiltInRegistries.ENTITY_TYPE,
            HandsOnFishing.MOD_ID);

    /**
     * What our rod casts. Tracked from as far as vanilla's bobber, its place sent every tick (a client never moves it itself), no
     * speeds sent; never saved or summoned.
     */
    public static final DeferredHolder<EntityType<?>, EntityType<TackleEntity>> TACKLE = ENTITY_TYPES.register("tackle",
            () -> EntityType.Builder.<TackleEntity>of(TackleEntity::new, MobCategory.MISC)
                    .noSave()
                    .noSummon()
                    .sized(0.25F, 0.25F)
                    .clientTrackingRange(4)
                    .updateInterval(1)
                    .setShouldReceiveVelocityUpdates(false)
                    .build(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ENTITY_TYPE, HandsOnFishing.id("tackle"))));

    /**
     * 1.21.11 line: a compound tag synced with an entity (vanilla's serializer for it is gone): the tackle's launch.
     */
    private static final DeferredRegister<net.minecraft.network.syncher.EntityDataSerializer<?>> SERIALIZERS = DeferredRegister.create(
            net.neoforged.neoforge.registries.NeoForgeRegistries.Keys.ENTITY_DATA_SERIALIZERS, HandsOnFishing.MOD_ID);
    public static final net.minecraft.network.syncher.EntityDataSerializer<net.minecraft.nbt.CompoundTag> COMPOUND_TAG =
            net.minecraft.network.syncher.EntityDataSerializer.forValueType(net.minecraft.network.codec.ByteBufCodecs.TRUSTED_COMPOUND_TAG);

    static {
        SERIALIZERS.register("compound_tag", () -> COMPOUND_TAG);
    }

    public static void register(net.neoforged.bus.api.IEventBus modBus) {
        ENTITY_TYPES.register(modBus);
        SERIALIZERS.register(modBus);
    }

    private FishingEntities() {
    }
}
