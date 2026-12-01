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
                    .build(HandsOnFishing.id("tackle").toString()));

    private FishingEntities() {
    }
}
