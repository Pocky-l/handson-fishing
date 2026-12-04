package com.pockyl.handson_fishing.life;

import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.fish.WaterAnimal;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.angler.FishTraits;
import com.pockyl.handson_fishing.compat.Starcatcher;

/**
 * What a living fish is: its kind and its roles (schooling, hunting, feeding at the bottom), read once from the tags as it comes to
 * life. A fish's entity type gives them through the entity tags; Starcatcher's one stand-in entity, dressed as each of its kinds,
 * takes them from the item tags {@code handson_fishing:life/*} of the fish it wears.
 */
final class Roles {
    static final TagKey<Item> WORN_SCHOOLS = ItemTags.create(HandsOnFishing.id("life/schools"));
    static final TagKey<Item> WORN_PREDATORS = ItemTags.create(HandsOnFishing.id("life/predators"));
    static final TagKey<Item> WORN_BOTTOM_FEEDERS = ItemTags.create(HandsOnFishing.id("life/bottom_feeders"));

    /** A cod's body, blocks wide: a stand-in's size is put beside it by the weights of its kind. */
    private static final float COD_WIDTH = 0.5F;

    private Roles() {
    }

    /** Fills in the kind and roles of {@code fish}, a stand-in by the fish it wears. */
    static void read(WaterAnimal fish, FishMind mind) {
        ItemStack worn = Starcatcher.wornFish(fish);
        if (worn.isEmpty()) {
            EntityType<?> type = fish.getType();
            mind.kind = type;
            mind.schools = type.builtInRegistryHolder().is(FishMind.SCHOOLS);
            mind.predator = type.builtInRegistryHolder().is(FishMind.PREDATORS);
            mind.bottomFeeder = type.builtInRegistryHolder().is(FishMind.BOTTOM_FEEDERS);
            mind.size = fish.getBbWidth();
        } else {
            mind.kind = worn.getItem();
            mind.schools = worn.is(WORN_SCHOOLS);
            mind.predator = worn.is(WORN_PREDATORS);
            mind.bottomFeeder = worn.is(WORN_BOTTOM_FEEDERS);
            mind.size = standInSize(worn.getItem());
        }
    }

    /**
     * A stand-in's box is the same for every kind it wears, so its size comes from its kind's weights: a cod's width grown by the
     * cube root of how much heavier the kind is.
     */
    private static float standInSize(Item kind) {
        FishTraits.Weights weights = FishTraits.of(kind);
        FishTraits.Weights cod = FishTraits.of(Items.COD);
        if (weights == null || cod == null) {
            return COD_WIDTH;
        }
        double ratio = (weights.min() + weights.max()) / (cod.min() + cod.max());
        return (float) Math.max(0.15D, Math.min(3.0D, COD_WIDTH * Math.cbrt(ratio)));
    }

    /** A stand-in that wears no fish yet: poured from a bucket, it is dressed only after it comes into the world. */
    static boolean undressed(WaterAnimal fish) {
        return Starcatcher.isStandIn(fish) && Starcatcher.wornFish(fish).isEmpty();
    }

    /** A stand-in dressed as a lava fish: it lives in lava, where none of the water's life fits. */
    static boolean inLava(WaterAnimal fish) {
        return Starcatcher.isStandIn(fish) && fish.fireImmune();
    }
}
