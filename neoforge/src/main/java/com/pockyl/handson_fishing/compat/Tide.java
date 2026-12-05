package com.pockyl.handson_fishing.compat;

import com.google.gson.JsonElement;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.angler.FishGuide;
import com.pockyl.handson_fishing.angler.FishTraits;
import com.pockyl.handson_fishing.compat.tide.TideBridge;
import com.pockyl.handson_fishing.compat.tide.TideRods;
import com.pockyl.handson_fishing.compat.tide.TideTackle;
import com.pockyl.handson_fishing.compat.tide.TideTooltips;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Tide 2, optional: its fish come to our hook by its own rules for the spot, get our weights from its sizes, and a catch on our
 * rod is written into its journal. Answered by {@link TideBridge} when Tide is installed, with "none" when it is not. Tide has no
 * API for other mods, so every call goes through {@link #guard}: should its internals change, the first failure is logged once
 * and the mod goes on as without Tide.
 */
public final class Tide {
    public static final String MOD_ID = "tide";

    private static volatile boolean broken;

    private Tide() {
    }

    public static boolean loaded() {
        return Loaded.VALUE && !broken;
    }

    /**
     * A rod that is Tide's own with Tide installed: its thirteen and vanilla's, which Tide makes one of its own (its line, its
     * minigame, its parts).
     */
    public static boolean isRod(Item item) {
        return Loaded.VALUE && (item == Items.FISHING_ROD || TideTackle.rod(item) != null);
    }

    /** A Tide rod's line, hook and bobber (empty when missing), then its baits; empty without Tide. */
    public static List<ItemStack> rodTackle(ItemStack rod) {
        return loaded() ? guard(() -> TideBridge.rodTackle(rod), List.of()) : List.of();
    }

    /** With Tide installed: its Beeline from beehives comes as our rod, and its tackle's tooltips lose what only its rods did. */
    public static void register(IEventBus modBus) {
        if (Loaded.VALUE) {
            NeoForge.EVENT_BUS.addListener(TideRods::onJoin);
            NeoForge.EVENT_BUS.addListener(TideRods::onPlayerTick);
            NeoForge.EVENT_BUS.addListener(EventPriority.LOW, TideTooltips::onTooltip);
        }
    }

    /**
     * Tide's fish of the kinds {@code takes} (a spoon's predators) for this water (biome, depth, temperature, season, time,
     * weather), read once for a bite; none without Tide or when none lives there.
     */
    public static CatchPool pool(ServerLevel level, Vec3 at, ItemStack rod, int luck, Predicate<Item> takes, RandomSource random,
            BooleanSupplier open) {
        return pool(level, at, rod, luck, takes, random, TideBridge.WATER, open);
    }

    /** Tide's lava fish for a float on lava at {@code at} (its fish data read with the medium lava); none without Tide. */
    public static CatchPool lavaPool(ServerLevel level, Vec3 at, ItemStack rod, int luck, Predicate<Item> takes, RandomSource random) {
        return pool(level, at, rod, luck, takes, random, TideBridge.LAVA, () -> false);
    }

    /** Tide's void fish for a float hung in the air at {@code at} (its medium void: the End's void); none without Tide. */
    public static CatchPool voidPool(ServerLevel level, Vec3 at, ItemStack rod, int luck, Predicate<Item> takes, RandomSource random) {
        return pool(level, at, rod, luck, takes, random, TideBridge.VOID, () -> false);
    }

    private static CatchPool pool(ServerLevel level, Vec3 at, ItemStack rod, int luck, Predicate<Item> takes, RandomSource random,
            String medium, BooleanSupplier open) {
        return loaded() ? guard(() -> TideBridge.pool(level, at, rod, luck, takes, random, medium, open), CatchPool.NONE) : CatchPool.NONE;
    }

    /** Where a float is, for {@link #first}. */
    public enum Medium { WATER, LAVA, AIR }

    /**
     * What Tide gives besides fish, before our own roll: a crate of the place (set down and opened, it holds its loot) or the
     * loot of one of its special places (a desert well, an ocean monument, the Nether, the underground), by Tide's own odds.
     * Nothing most times, and always without Tide. {@code table} rolls a fishing loot table at the float.
     */
    public static TideExtras first(ServerLevel level, Vec3 at, ItemStack rod, ItemStack bait, int luck, Medium medium,
            BooleanSupplier open, RandomSource random, Function<ResourceKey<LootTable>, List<ItemStack>> table) {
        if (!loaded()) {
            return TideExtras.NONE;
        }
        String name = switch (medium) {
            case WATER -> TideBridge.WATER;
            case LAVA -> TideBridge.LAVA;
            case AIR -> TideBridge.VOID;
        };
        return guard(() -> TideBridge.first(level, at, rod, bait, luck, name, open, random, table), TideExtras.NONE);
    }

    /** A catch was landed from lava or from the air: Tide's advancements for fishing in lava and in the void. */
    public static void fished(ServerPlayer angler, boolean lava, boolean air) {
        if (loaded() && (lava || air)) {
            guard(() -> {
                TideBridge.fished(angler, lava, air);
                return null;
            }, null);
        }
    }

    /**
     * The catch with a fish of vanilla's rolled again among Tide's for the spot ({@link #pool}, read only when it is asked):
     * vanilla's table still decides fish, junk or treasure, and other mods' fish in it stay theirs. Unchanged without Tide, when
     * the first stack is no fish of vanilla's, or when Tide has no such fish for the spot.
     */
    public static List<ItemStack> reroll(List<ItemStack> loot, Supplier<CatchPool> pool, RandomSource random) {
        if (!loaded() || loot.isEmpty() || !vanillaFish(loot.get(0).getItem())) {
            return loot;
        }
        ItemStack fish = guard(() -> pool.get().pick(random), ItemStack.EMPTY);
        if (fish.isEmpty()) {
            return loot;
        }
        List<ItemStack> rolled = new ArrayList<>(loot);
        rolled.set(0, fish);
        return rolled;
    }

    /** Tide's sizes of a kind as our weights, null when Tide has none for it. */
    @Nullable
    public static FishTraits.Weights weights(Item kind) {
        return loaded() ? guard(() -> TideBridge.weights(kind), null) : null;
    }

    /** Tide's fish data as it is now (a new object after each reload and login), for the journal to see it changed; null without Tide. */
    @Nullable
    public static Object journalSource() {
        return loaded() ? guard(TideBridge::source, null) : null;
    }

    /** Tide's fish of the water, which our rod catches, each with where and when Tide says it comes; none without Tide. */
    public static List<FishGuide.Entry> journal() {
        return loaded() ? guard(TideBridge::journal, List.of()) : List.of();
    }

    /**
     * A fish landed on our rod, before it goes into the inventory: its length as Tide keeps it (from our weight), and its entry in
     * the angler's Tide journal unlocked and counted.
     */
    public static void landed(ServerPlayer angler, ItemStack fish) {
        if (loaded()) {
            guard(() -> {
                TideBridge.landed(angler, fish);
                return null;
            }, null);
        }
    }

    /** Leaves the recipes of Tide's retired rods and hooks out of the recipes being loaded. */
    public static void dropRetiredRecipes(Map<ResourceLocation, JsonElement> recipes) {
        if (Loaded.VALUE) {
            int dropped = TideTackle.dropRecipes(recipes);
            HandsOnFishing.LOGGER.debug("Left out {} recipes of Tide's retired rods and hooks", dropped);
        }
    }

    /** Cod, salmon, tropical fish, pufferfish: the fish Tide rolls again. */
    public static boolean vanillaFish(Item kind) {
        return kind == Items.COD || kind == Items.SALMON || kind == Items.TROPICAL_FISH || kind == Items.PUFFERFISH;
    }

    /**
     * Whether {@code entity} is one of Tide's: its renderer slants a fish by its own rise and fall (setting the fish's pitch from it)
     * and lays it on its side out of water. An id check only, no class of Tide's.
     */
    public static boolean isTideEntity(Entity entity) {
        return loaded() && MOD_ID.equals(BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getNamespace());
    }

    private static <T> T guard(Supplier<T> call, T none) {
        try {
            return call.get();
        } catch (RuntimeException | LinkageError e) {
            if (!broken) {
                broken = true;
                HandsOnFishing.LOGGER.warn("Tide compatibility is off: this version of Tide is not the one it was made for", e);
            }
            return none;
        }
    }

    /** Read once, the first time it is asked: the mod list is complete by then. */
    private static final class Loaded {
        static final boolean VALUE = ModList.get().isLoaded(MOD_ID);
    }
}
