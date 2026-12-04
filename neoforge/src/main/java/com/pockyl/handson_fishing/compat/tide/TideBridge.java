package com.pockyl.handson_fishing.compat.tide;

import com.li64.tide.data.SendableDataMap;
import com.li64.tide.data.TideData;
import com.li64.tide.data.fishing.CatchResult;
import com.li64.tide.data.fishing.FishData;
import com.li64.tide.data.fishing.FishingContext;
import com.li64.tide.data.fishing.SizeData;
import com.li64.tide.data.fishing.conditions.FishingCondition;
import com.li64.tide.data.fishing.conditions.types.FishingMediumCondition;
import com.li64.tide.data.fishing.conditions.types.MoonPhaseCondition;
import com.li64.tide.data.fishing.conditions.types.OpenWaterCondition;
import com.li64.tide.data.fishing.conditions.types.SaltwaterCondition;
import com.li64.tide.data.fishing.conditions.types.TimeOfDayCondition;
import com.li64.tide.data.fishing.conditions.types.WeatherCondition;
import com.li64.tide.data.fishing.conditions.types.WeatherType;
import com.li64.tide.data.item.TideItemData;
import com.li64.tide.data.rods.BaitContents;
import com.li64.tide.data.rods.CustomRodManager;
import com.li64.tide.data.player.TidePlayerData;
import com.li64.tide.compat.seasons.SeasonsCompat;
import com.li64.tide.config.TideServerConfig;
import com.li64.tide.util.TideUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.angler.Catches;
import com.pockyl.handson_fishing.angler.FishGuide;
import com.pockyl.handson_fishing.angler.FishTraits;
import com.pockyl.handson_fishing.compat.Aquaculture;
import com.pockyl.handson_fishing.compat.CatchPool;
import com.pockyl.handson_fishing.rod.RodTackle;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Predicate;

/**
 * The only class that calls Tide: reached through {@link com.pockyl.handson_fishing.compat.Tide} only when it is installed, so
 * none of its classes is ever loaded without it. Tide's fish data ({@code data/<ns>/fishing/fish}) is read as Tide's own hook
 * reads it, but without a hook: Tide builds such a context itself for its spawn rules.
 */
public final class TideBridge {
    /** Fulton's condition factor 1: a fish of {@code L} cm weighs {@code 0.01 L^3} grams. Tide keeps lengths, we keep weights. */
    private static final double GRAMS_PER_CUBIC_CM = 0.01D;
    private static final double GRAMS_PER_POUND = 453.59237D;
    /** Where Tide puts the fish data it makes up for unknown fish of vanilla's fishing table: those stay that table's. */
    private static final String GENERATED = "generated/";

    /** Our weights from Tide's sizes, for the data map they were read from (Tide replaces the map on reload and on login). */
    private static volatile Sizes sizes = new Sizes(null, Map.of());

    private record Sizes(@Nullable Object source, Map<Item, FishTraits.Weights> weights) {
    }

    private TideBridge() {
    }

    /**
     * Tide's fish of the kinds {@code takes} for the water at {@code at}, each by Tide's conditions and weights, read once for a
     * bite. Tide's entries made up for fish of vanilla's table (Aquaculture's among them) and any of Aquaculture's are left out:
     * vanilla's table gives those already, by their own mod's rules.
     */
    public static CatchPool pool(ServerLevel level, Vec3 at, ItemStack rod, int luck, Predicate<Item> takes, RandomSource random) {
        return pool(level, at, rod, luck, takes, random, false);
    }

    /** As {@link #pool(ServerLevel, Vec3, ItemStack, int, Predicate, RandomSource)}; {@code lava}: the float rides lava (Tide's medium). */
    public static CatchPool pool(ServerLevel level, Vec3 at, ItemStack rod, int luck, Predicate<Item> takes, RandomSource random,
            boolean lava) {
        SendableDataMap<FishData> data = TideData.FISH == null ? null : TideData.FISH.get();
        if (data == null) {
            return CatchPool.NONE;
        }
        Item hook = RodTackle.hookStack(rod).getItem();
        FishingContext context = context(level, at, rod, luck, random, TideTackle.temperatureShift(hook), lava ? "lava" : "water");
        boolean twilight = TideTackle.twilight(hook);
        CatchPool.Builder pool = new CatchPool.Builder();
        for (Map.Entry<ResourceLocation, FishData> entry : data.data.entrySet()) {
            FishData fish = entry.getValue();
            Item kind = kind(fish);
            if (entry.getKey().getPath().startsWith(GENERATED) || kind == null
                    || BuiltInRegistries.ITEM.getKey(kind).getNamespace().equals(Aquaculture.MOD_ID) || !takes.test(kind)) {
                continue;
            }
            double weight;
            try {
                if (!fish.isValid() || !keep(fish, context, twilight)) {
                    continue;
                }
                weight = fish.weight(context);
            } catch (RuntimeException e) {
                // A condition that needs Tide's own hook (open water, the rod's enchantments read through it): not for ours.
                continue;
            }
            pool.add(weight, () -> {
                CatchResult result = fish.getResult(context);
                return result.items().isEmpty() ? ItemStack.EMPTY : result.items().get(0);
            });
        }
        return pool.build();
    }

    /**
     * Whether Tide keeps this fish for the spot: its own test, or with Tide's twilight hook on our rod its hours turned round as
     * Tide turns them for its own hook (the hour read twelve hours on). Its other conditions read the spot as Tide's do.
     */
    private static boolean keep(FishData fish, FishingContext context, boolean twilight) {
        if (!twilight) {
            return fish.shouldKeep(context);
        }
        long turned = (TideUtils.getTimeOfDay(context.level()) + 12000L) % 24000L;
        for (FishingCondition condition : fish.conditions()) {
            boolean met = condition instanceof TimeOfDayCondition time
                    ? time.getRanges().stream().anyMatch(range -> range.contains(turned))
                    : condition.test(context);
            if (!met) {
                return false;
            }
        }
        return true;
    }

    /** For the tests: the water's temperature as Tide reads it at {@code pos} with this rod's hook. */
    public static float temperature(ServerLevel level, BlockPos pos, ItemStack rod) {
        return context(level, Vec3.atCenterOf(pos), rod, 0, level.random, TideTackle.temperatureShift(RodTackle.hookStack(rod).getItem()))
                .temperature();
    }

    /**
     * What Tide's fishing hook would know of the spot, from our float; {@code warmer}: the fiery hook's warmth (the permafrost's
     * cold below 0), added as Tide adds it for its own hook.
     */
    private static FishingContext context(ServerLevel level, Vec3 at, ItemStack rod, int luck, RandomSource random, float warmer) {
        return context(level, at, rod, luck, random, warmer, "water");
    }

    private static FishingContext context(ServerLevel level, Vec3 at, ItemStack rod, int luck, RandomSource random, float warmer,
            String medium) {
        BlockPos pos = BlockPos.containing(at);
        Holder<Biome> biome = level.getBiome(pos);
        return new FishingContext(level, null, rod, random, at, pos, luck, medium, biome,
                TideUtils.findClosestNonWaterBiome(level, pos, 12, 2).orElse(biome), level.dimension(),
                Mth.clamp(TideUtils.getTemperatureAt(pos, level) + warmer, -1.0F, 1.0F), level.getMoonPhase(), SeasonsCompat.getSeason(level));
    }

    /** A kind's weights from its Tide sizes: its typical smallest to its record; null when Tide has no sizes for it. */
    @Nullable
    public static FishTraits.Weights weights(Item kind) {
        SendableDataMap<FishData> data = TideData.FISH == null ? null : TideData.FISH.get();
        Sizes known = sizes;
        if (known.source() != data) {
            known = new Sizes(data, read(data));
            sizes = known;
        }
        return known.weights().get(kind);
    }

    /** Tide's fish data as it is now: a new map after each reload and login (the client's is the server's, synced). */
    @Nullable
    public static Object source() {
        return TideData.FISH == null ? null : TideData.FISH.get();
    }

    /**
     * Tide's fish our rod can catch, for the journal: those {@link #pool} rolls (not its made-up entries, Aquaculture's or vanilla's),
     * of water and lava (on a lava-proof hook; not its void fish, nor a fish of open water, which wants its own float). Each with its place as
     * Tide's journal names it (Tide's words, in Tide's languages) mapped onto ours, and the hours, weather and moon it wants.
     */
    public static List<FishGuide.Entry> journal() {
        SendableDataMap<FishData> data = TideData.FISH == null ? null : TideData.FISH.get();
        if (data == null) {
            return List.of();
        }
        List<FishGuide.Entry> entries = new ArrayList<>();
        // By id, so the server and every client list them alike.
        for (Map.Entry<ResourceLocation, FishData> entry : new TreeMap<>(data.data).entrySet()) {
            FishData fish = entry.getValue();
            Item kind = kind(fish);
            String namespace = kind == null ? "" : BuiltInRegistries.ITEM.getKey(kind).getNamespace();
            if (entry.getKey().getPath().startsWith(GENERATED) || namespace.equals(Aquaculture.MOD_ID) || namespace.equals("minecraft")) {
                continue;
            }
            try {
                if (kind == null || !fish.isValid() || !fishable(fish.conditions())) {
                    continue;
                }
                String location = fish.profile().location().orElse("");
                boolean salt = fish.conditions().stream().anyMatch(condition -> condition instanceof SaltwaterCondition);
                String words = location + " " + fish.profile().group().name() + (salt ? " saltwater" : "");
                entries.add(new FishGuide.Entry(kind, FishGuide.habitatOf(words), location.isEmpty() ? List.of() : List.of(location),
                        when(fish.conditions())));
            } catch (RuntimeException e) {
                // One odd entry (another mod's data) stays out of the book; the rest of Tide's fish are still listed.
            }
        }
        return entries;
    }

    /** Whether a fish with these conditions bites on our float: in water or lava, not in the void nor only in open water. */
    private static boolean fishable(List<FishingCondition> conditions) {
        for (FishingCondition condition : conditions) {
            if (condition instanceof FishingMediumCondition medium && !medium.getMediumId().endsWith("water")
                    && !medium.getMediumId().endsWith("lava") || condition instanceof OpenWaterCondition) {
                return false;
            }
        }
        return true;
    }

    /** The hours, weather and moon a fish wants, as the journal's words. */
    private static List<String> when(List<FishingCondition> conditions) {
        List<String> when = new ArrayList<>();
        for (FishingCondition condition : conditions) {
            String word = null;
            if (condition instanceof TimeOfDayCondition time) {
                word = FishGuide.hoursOf(tick -> time.getRanges().stream().anyMatch(range -> range.contains(tick)));
            } else if (condition instanceof WeatherCondition weather) {
                List<WeatherType> types = weather.getWeatherTypes();
                word = types.contains(WeatherType.RAIN) ? "rain" : types.contains(WeatherType.STORM) ? "storm"
                        : types.contains(WeatherType.CLEAR) ? "clear" : null;
            } else if (condition instanceof MoonPhaseCondition moon) {
                word = FishGuide.moonOf(moon.getPhases());
            }
            if (word != null && !when.contains(word)) {
                when.add(word);
            }
        }
        return when;
    }

    private static Map<Item, FishTraits.Weights> read(@Nullable SendableDataMap<FishData> data) {
        if (data == null) {
            return Map.of();
        }
        Map<Item, FishTraits.Weights> read = new HashMap<>();
        data.data.forEach((id, fish) -> {
            if (id.getPath().startsWith(GENERATED) || fish.size().isEmpty()) {
                return;
            }
            Item item = kind(fish);
            if (item == null) {
                return;
            }
            SizeData size = fish.size().get();
            double low = size.recordLowCm().orElse(size.typicalLowCm());
            double min = Math.max(FishTraits.LIGHTEST, pounds(low));
            double max = pounds(Math.max(size.recordHighCm(), size.typicalHighCm()));
            if (min > 0.0D && max > min) {
                read.put(item, new FishTraits.Weights(min, max));
            }
        });
        return Map.copyOf(read);
    }

    /**
     * The landed fish's length as Tide records it, from our weight (when Tide keeps lengths on items or in its journal), then the
     * catch logged in the angler's journal: the entry unlocked with Tide's toast, the length counted. Fish Tide does not know pass.
     */
    public static void landed(ServerPlayer angler, ItemStack fish) {
        if (!TideUtils.isJournalFish(fish)) {
            return;
        }
        TideServerConfig.Items.SizeMode mode = com.li64.tide.Tide.SERVER_CONFIG.items.fishItemSizes;
        double weight = Catches.weight(fish);
        boolean ours = weight > 0.0D && mode != TideServerConfig.Items.SizeMode.NEVER;
        if (ours) {
            TideItemData.FISH_LENGTH.set(fish, length(weight));
        }
        TideUtils.tryLogCatch(fish, angler);
        if (ours && mode != TideServerConfig.Items.SizeMode.ALWAYS) {
            // Counted in the journal only, as Tide does in this mode: the item keeps no length.
            TideItemData.FISH_LENGTH.remove(fish);
        }
    }

    /** For the tests: the length Tide keeps on a fish item, cm; below 0 when it keeps none. */
    public static double lengthOn(ItemStack fish) {
        return TideItemData.FISH_LENGTH.isPresent(fish) ? TideItemData.FISH_LENGTH.get(fish) : -1.0D;
    }

    /** For the tests: whether the angler's Tide journal has this fish unlocked, with a catch counted. */
    public static boolean inJournal(ServerPlayer angler, Item fish) {
        TidePlayerData data = TidePlayerData.getOrCreate(angler);
        return data.isFishUnlocked(new ItemStack(fish)) && data.getDataFor(fish).flatMap(entry -> entry.stats).isPresent();
    }

    /** The item of a Tide fish entry; null when it names no registered item. */
    @Nullable
    private static Item kind(FishData fish) {
        return fish.fish().isBound() ? fish.fish().value() : null;
    }

    /** Pounds of a fish this many centimetres long. */
    public static double pounds(double cm) {
        return GRAMS_PER_CUBIC_CM * cm * cm * cm / GRAMS_PER_POUND;
    }

    /**
     * A Tide rod's parts, copies: its line, hook and bobber (each empty when it has none; Tide's getters would give its default
     * part), then its baits.
     */
    public static List<ItemStack> rodTackle(ItemStack rod) {
        List<ItemStack> parts = new ArrayList<>();
        parts.add(CustomRodManager.hasLine(rod) ? CustomRodManager.getLine(rod).copy() : ItemStack.EMPTY);
        parts.add(CustomRodManager.hasHook(rod) ? CustomRodManager.getHook(rod).copy() : ItemStack.EMPTY);
        parts.add(CustomRodManager.hasBobber(rod) ? CustomRodManager.getBobber(rod).copy() : ItemStack.EMPTY);
        for (ItemStack bait : TideItemData.BAIT_CONTENTS.getOrDefault(rod, new BaitContents()).items()) {
            parts.add(bait.copy());
        }
        return parts;
    }

    /** A Tide rod with these parts on it, as Tide stores them (game tests). */
    public static ItemStack rodWith(Item rod, ItemStack line, ItemStack hook, ItemStack bobber, List<ItemStack> baits) {
        ItemStack stack = new ItemStack(rod);
        CustomRodManager.setLine(stack, line);
        CustomRodManager.setHook(stack, hook);
        CustomRodManager.setBobber(stack, bobber);
        TideItemData.BAIT_CONTENTS.set(stack, new BaitContents(baits));
        return stack;
    }

    /** Centimetres of a fish this many pounds heavy, to a tenth. */
    public static double length(double pounds) {
        return Math.round(Math.cbrt(pounds * GRAMS_PER_POUND / GRAMS_PER_CUBIC_CM) * 10.0D) / 10.0D;
    }
}
