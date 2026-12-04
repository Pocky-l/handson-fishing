package com.pockyl.handson_fishing.compat.starcatcher;

import com.wdiscute.starcatcher.SCConfig;
import com.wdiscute.starcatcher.data.CaughtFishInfo;
import com.wdiscute.starcatcher.data.FishCaughtCounter;
import com.wdiscute.starcatcher.data.attachments.FishingGuideAttachment;
import com.wdiscute.starcatcher.fish.CatchInfo;
import com.wdiscute.starcatcher.fish.FishApi;
import com.wdiscute.starcatcher.fish.FishProperties;
import com.wdiscute.starcatcher.fish.SizeAndWeight;
import com.wdiscute.starcatcher.registry.SCDataComponents;
import com.wdiscute.starcatcher.registry.SCItems;
import com.wdiscute.starcatcher.registry.fishrestrictions.AbstractFishRestriction;
import com.wdiscute.starcatcher.registry.fishrestrictions.CaughtLimitRestriction;
import com.wdiscute.starcatcher.registry.fishrestrictions.DaytimeRestriction;
import com.wdiscute.starcatcher.registry.fishrestrictions.LuckRestriction;
import com.wdiscute.starcatcher.registry.fishrestrictions.RarityCountRestriction;
import com.wdiscute.starcatcher.registry.fishrestrictions.WeatherRestriction;
import com.wdiscute.starcatcher.registry.items.StarcatcherFishingRodItem;
import com.wdiscute.utils.MaybeStack;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.util.LogicalSidedProvider;
import net.minecraftforge.fml.LogicalSide;
import net.minecraftforge.server.ServerLifecycleHooks;
import net.nikdo53.neobackports.io.components.DataComponentType;
import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.angler.Catches;
import com.pockyl.handson_fishing.angler.FishTraits;
import com.pockyl.handson_fishing.compat.Aquaculture;
import com.pockyl.handson_fishing.compat.CatchPool;
import com.pockyl.handson_fishing.compat.Tide;
import com.pockyl.handson_fishing.rod.RodTackle;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * The only class that calls Starcatcher: reached through {@link com.pockyl.handson_fishing.compat.Starcatcher} only when it is
 * installed, so none of its classes is ever loaded without it. Its fish are a data pack registry ({@code starcatcher:fish}); the
 * chance of each for the spot is worked out as Starcatcher's own {@code FishApi.calculateChance}, with our float where its bob would
 * be, except that what is about the angler (catch limits, ranks caught, luck) reads the angler: its bob carries the player, ours
 * does not.
 */
public final class StarcatcherBridge {
    private static final double GRAMS_PER_POUND = 453.59237D;
    /** What Starcatcher's chance gives for a fish that cannot come there at all. */
    private static final int IMPOSSIBLE = -9999;

    /** Our weights from Starcatcher's sizes, for the registry they were read from (a new one on each reload and login). */
    private static volatile Sizes sizes = new Sizes(null, Map.of());

    private record Sizes(@Nullable Object source, Map<Item, FishTraits.Weights> weights) {
    }

    private StarcatcherBridge() {
    }

    /**
     * Starcatcher's fish of the kinds {@code takes} for the water at {@code tackle}, each by its chance there with our bait as its
     * bait, read once for a bite. Only fish of {@code #minecraft:fishes} (its crabs, eels and shrimps are not fish to our fight);
     * fish Tide knows come as Tide's, Aquaculture's from vanilla's table.
     */
    public static CatchPool pool(Entity tackle, Player angler, ItemStack rod, ItemStack bait, Predicate<Item> takes) {
        Level level = tackle.level();
        ItemStack baited = rod.copy();
        SCDataComponents.set(baited, SCDataComponents.BAIT, bait.isEmpty() ? MaybeStack.EMPTY : new MaybeStack(bait.copy()));
        // What its hooks and baits do to the catch, done here as its modifiers do it for its bob: kinds not in the guide more often,
        // and the hour and weather not asked.
        int newKinds = StarcatcherTackle.newKinds(RodTackle.hookStack(rod).getItem(), bait.getItem());
        Set<ResourceLocation> caught = newKinds > 0 ? FishingGuideAttachment.getFishesCaught(angler).keySet() : Set.of();
        boolean anyWeather = StarcatcherTackle.anyWeather(bait.getItem());
        CatchPool.Builder pool = new CatchPool.Builder();
        for (FishProperties fp : FishApi.getFishes(level)) {
            Item kind = fp.catchInfo().fish().toItem();
            if (kind == null || kind == Items.AIR || !new ItemStack(kind).is(ItemTags.FISHES) || !takes.test(kind)
                    || BuiltInRegistries.ITEM.getKey(kind).getNamespace().equals(Aquaculture.MOD_ID)
                    || Tide.weights(kind) != null && !Tide.vanillaFish(kind)) {
                continue;
            }
            int chance;
            try {
                chance = chance(fp, tackle, angler, level, baited, anyWeather);
            } catch (RuntimeException e) {
                // A restriction that needs Starcatcher's own bob: not for ours.
                continue;
            }
            if (newKinds > 0 && chance > 0 && !caught.contains(FishApi.getKey(level, fp))) {
                // Starcatcher puts a new kind that many more times in its pool, where each kind is in it as often as its chance.
                chance += newKinds;
            }
            pool.add(chance, () -> new ItemStack(kind));
        }
        return pool.build();
    }

    /**
     * Starcatcher's chance of a fish: its base chance with each restriction's say, stopped by the first that forbids it; the hour and
     * weather not asked with {@code anyWeather}.
     */
    private static int chance(FishProperties fp, Entity tackle, Player angler, Level level, ItemStack rod, boolean anyWeather) {
        int chance = fp.baseChance();
        for (AbstractFishRestriction restriction : fp.restrictions()) {
            if (anyWeather && (restriction instanceof DaytimeRestriction || restriction instanceof WeatherRestriction)) {
                continue;
            }
            Entity who = restriction instanceof CaughtLimitRestriction || restriction instanceof RarityCountRestriction
                    || restriction instanceof LuckRestriction ? angler : tackle;
            int add = restriction.adjustChance(chance, level, fp, who, rod, AbstractFishRestriction.Context.FISHING);
            if (add == IMPOSSIBLE) {
                return 0;
            }
            chance += add;
        }
        return chance;
    }

    /** A kind's weights from its Starcatcher size: its average weight less and more one deviation; null when it has none. */
    @Nullable
    public static FishTraits.Weights weights(Item kind) {
        Registry<FishProperties> registry = registry();
        Sizes known = sizes;
        if (known.source() != registry) {
            known = new Sizes(registry, read(registry));
            sizes = known;
        }
        return known.weights().get(kind);
    }

    private static Map<Item, FishTraits.Weights> read(@Nullable Registry<FishProperties> registry) {
        if (registry == null) {
            return Map.of();
        }
        Map<Item, FishTraits.Weights> read = new HashMap<>();
        for (FishProperties fp : registry) {
            Item kind = fp.catchInfo().fish().toItem();
            SizeAndWeight size = fp.sizeWeight();
            if (kind == null || kind == Items.AIR || read.containsKey(kind)) {
                continue;
            }
            double min = Math.max(FishTraits.LIGHTEST, (size.weightAverage() - size.weightDeviation()) / GRAMS_PER_POUND);
            double max = (size.weightAverage() + size.weightDeviation()) / GRAMS_PER_POUND;
            if (max > min) {
                read.put(kind, new FishTraits.Weights(min, max));
            }
        }
        return Map.copyOf(read);
    }

    /** Starcatcher's fish registry where this runs: the server's, else the client's world's; null when there is none. */
    @Nullable
    private static Registry<FishProperties> registry() {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        RegistryAccess access = server != null ? server.registryAccess()
                : LogicalSidedProvider.CLIENTWORLD.get(LogicalSide.CLIENT).map(Level::registryAccess).orElse(null);
        return access == null ? null : access.registry(com.wdiscute.starcatcher.Starcatcher.FISH_REGISTRY_KEY).orElse(null);
    }

    /**
     * The landed fish written as Starcatcher writes its own: its size, weight, rank and rarity on the item (when its settings keep
     * them on items), then the catch in the angler's guide (entry, counts, the toast) and its statistics. Fish it does not know pass.
     * True when it counted the fish as a fish caught: a fish entry (Starcatcher adds the statistic itself then).
     */
    public static boolean landed(ServerPlayer angler, ItemStack fish, int ticks, boolean perfect) {
        Level level = angler.level();
        FishProperties fp = of(level, fish.getItem());
        if (fp == null) {
            return false;
        }
        double weight = Catches.weight(fish);
        float percentile = 50.0F;
        if (weight > 0.0D) {
            float grams = (float) (weight * GRAMS_PER_POUND);
            percentile = percentile(fp.sizeWeight(), grams);
            if (fp.hasGuideEntry() && SCConfig.SAVE_DATA_TO_ITEMS.get()) {
                SCDataComponents.set(fish, SCDataComponents.CAUGHT_FISH_INFO,
                        new CaughtFishInfo(fp.sizeWeight().getSizeForPercentile(percentile), grams, percentile, fp.rarity()));
            }
        }
        FishCaughtCounter.awardFishCaughtCounter(fp, FishApi.getKey(level, fp), angler, Math.max(1, ticks), percentile, perfect, true, false, true);
        giveGuide(angler);
        // Starcatcher adds the fish-caught statistic for its fish entries only (not trophies, secrets or messages).
        return fp.catchInfo().fishEntryType() == CatchInfo.FishEntryType.FISH;
    }

    /** Starcatcher's fish entry for a kind (one with a guide entry first), null when it has none. */
    @Nullable
    private static FishProperties of(Level level, Item kind) {
        FishProperties found = null;
        for (FishProperties fp : FishApi.getFishes(level)) {
            if (fp.catchInfo().fish().toItem() == kind && (found == null || fp.hasGuideEntry() && !found.hasGuideEntry())) {
                found = fp;
            }
        }
        return found;
    }

    /**
     * Where a weight is among its kind's, as Starcatcher ranks it: 50 its average, 0 a deviation over it (and any heavier), 100 a
     * deviation under it.
     */
    static float percentile(SizeAndWeight size, float grams) {
        if (size.weightDeviation() <= 0.0F) {
            return 50.0F;
        }
        return Mth.clamp(50.0F * (1.0F - (grams - size.weightAverage()) / size.weightDeviation()), 0.0F, 100.0F);
    }

    /**
     * Its guide, given with the angler's first fish on our rod as Starcatcher gives it (with its rod) on the first fish of vanilla's
     * rod, once, by its own mark and setting.
     */
    private static void giveGuide(ServerPlayer angler) {
        if (!SCConfig.GIVE_ROD.get() || FishingGuideAttachment.getFishedRod(angler)) {
            return;
        }
        FishingGuideAttachment.setFishedRod(angler, true);
        ItemStack guide = new ItemStack(SCItems.GUIDE.get());
        if (!angler.getInventory().add(guide)) {
            angler.drop(guide, false);
        }
    }

    /** Whether the item is one of Starcatcher's rods. */
    public static boolean isRod(Item item) {
        return item instanceof StarcatcherFishingRodItem;
    }

    /** Starcatcher's rods in this game. */
    public static List<Item> rods() {
        return BuiltInRegistries.ITEM.stream().filter(StarcatcherFishingRodItem.class::isInstance).toList();
    }

    /** The hook, bobber and bait on one of its rods, in that order (each empty without one). */
    public static List<ItemStack> tackle(ItemStack rod) {
        return List.of(part(rod, SCDataComponents.HOOK), part(rod, SCDataComponents.BOBBER), part(rod, SCDataComponents.BAIT));
    }

    private static ItemStack part(ItemStack rod, Supplier<DataComponentType<MaybeStack>> slot) {
        MaybeStack stack = SCDataComponents.getOrDefault(rod, slot, MaybeStack.EMPTY);
        return stack == null ? ItemStack.EMPTY : stack.toStack().copy();
    }

    /** For the tests: one of its rods with this hook, bobber and bait on it. */
    public static ItemStack rodWith(Item rod, ItemStack hook, ItemStack bobber, ItemStack bait) {
        ItemStack stack = new ItemStack(rod);
        SCDataComponents.set(stack, SCDataComponents.HOOK, new MaybeStack(hook.copy()));
        SCDataComponents.set(stack, SCDataComponents.BOBBER, new MaybeStack(bobber.copy()));
        SCDataComponents.set(stack, SCDataComponents.BAIT, bait.isEmpty() ? MaybeStack.EMPTY : new MaybeStack(bait.copy()));
        return stack;
    }

    /** For the tests: whether the angler's Starcatcher guide has this kind caught. */
    public static boolean inGuide(ServerPlayer angler, Item kind) {
        FishProperties fp = of(angler.level(), kind);
        ResourceLocation key = fp == null ? null : FishApi.getKey(angler.level(), fp);
        return key != null && FishingGuideAttachment.getFishesCaught(angler).containsKey(key);
    }

    /** Whether Starcatcher keeps its caught-fish info on this item (its tooltip shows the size and weight then). */
    public static boolean hasCaughtInfo(ItemStack fish) {
        return SCDataComponents.has(fish, SCDataComponents.CAUGHT_FISH_INFO);
    }

    /** For the tests: the weight in grams Starcatcher keeps on a fish item, below 0 when it keeps none. */
    public static double gramsOn(ItemStack fish) {
        return SCDataComponents.has(fish, SCDataComponents.CAUGHT_FISH_INFO) ? SCDataComponents.get(fish, SCDataComponents.CAUGHT_FISH_INFO).weight() : -1.0D;
    }
}
