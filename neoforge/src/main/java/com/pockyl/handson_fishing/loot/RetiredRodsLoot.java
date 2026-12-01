package com.pockyl.handson_fishing.loot;

import com.google.common.base.Suppliers;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.neoforged.neoforge.common.loot.LootModifier;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.rod.RetiredRods;

import java.util.function.Supplier;

/**
 * Loot that would give a retired rod (vanilla's fishing junk, Aquaculture's Neptune's Bounty, any other table) gives our rod of
 * the same material instead. Applied to every loot table by {@code data/neoforge/loot_modifiers/global_loot_modifiers.json}.
 */
public final class RetiredRodsLoot extends LootModifier {
    public static final DeferredRegister<MapCodec<? extends IGlobalLootModifier>> SERIALIZERS = DeferredRegister.create(
            NeoForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS, HandsOnFishing.MOD_ID);
    private static final Supplier<MapCodec<RetiredRodsLoot>> CODEC = Suppliers.memoize(() -> RecordCodecBuilder.mapCodec(
            instance -> codecStart(instance).apply(instance, RetiredRodsLoot::new)));

    static {
        SERIALIZERS.register("retired_rods", CODEC);
    }

    public RetiredRodsLoot(java.util.Optional<net.minecraft.core.Holder<LootItemCondition>> condition, int priority) {
        super(condition, priority);
    }

    public static void register(IEventBus modBus) {
        SERIALIZERS.register(modBus);
    }

    @Override
    protected ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> loot, LootContext context) {
        for (int i = 0; i < loot.size(); i++) {
            ItemStack replacement = RetiredRods.replacement(loot.get(i));
            if (replacement != null) {
                loot.set(i, replacement);
            }
        }
        return loot;
    }

    @Override
    public MapCodec<? extends IGlobalLootModifier> codec() {
        return CODEC.get();
    }
}
