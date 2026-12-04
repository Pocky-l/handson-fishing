package com.pockyl.handson_fishing.loot;

import com.google.common.base.Suppliers;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.loot.IGlobalLootModifier;
import net.minecraftforge.common.loot.LootModifier;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.rod.RetiredRods;

import java.util.function.Supplier;

/**
 * Loot that would give a retired rod (vanilla's fishing junk, Aquaculture's Neptune's Bounty, any other table) gives our rod of
 * the same material instead. Applied to every loot table by {@code data/forge/loot_modifiers/global_loot_modifiers.json}.
 */
public final class RetiredRodsLoot extends LootModifier {
    public static final DeferredRegister<Codec<? extends IGlobalLootModifier>> SERIALIZERS = DeferredRegister.create(
            ForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS, HandsOnFishing.MOD_ID);
    private static final Supplier<Codec<RetiredRodsLoot>> CODEC = Suppliers.memoize(() -> RecordCodecBuilder.create(
            instance -> codecStart(instance).apply(instance, RetiredRodsLoot::new)));

    static {
        SERIALIZERS.register("retired_rods", CODEC);
    }

    public RetiredRodsLoot(LootItemCondition[] conditions) {
        super(conditions);
    }

    /** The modifier, and the same swap in villagers' and the wandering trader's trades ({@link RetiredRodsTrades}). */
    public static void register(IEventBus modBus) {
        SERIALIZERS.register(modBus);
        MinecraftForge.EVENT_BUS.addListener(RetiredRodsTrades::onVillagerTrades);
        MinecraftForge.EVENT_BUS.addListener(RetiredRodsTrades::onWandererTrades);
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
    public Codec<? extends IGlobalLootModifier> codec() {
        return CODEC.get();
    }
}
