package com.pockyl.handson_fishing.compat.starcatcher;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.wdiscute.starcatcher.SCConfig;
import com.wdiscute.starcatcher.SCTags;
import com.wdiscute.starcatcher.data.CaughtFishInfo;
import com.wdiscute.starcatcher.data.FishCaughtCounter;
import com.wdiscute.starcatcher.data.MessagesSavedData;
import com.wdiscute.starcatcher.data.attachments.FishingGuideAttachment;
import com.wdiscute.starcatcher.fish.CatchInfo;
import com.wdiscute.starcatcher.fish.FishApi;
import com.wdiscute.starcatcher.fish.FishOfTheDay;
import com.wdiscute.starcatcher.fish.FishProperties;
import com.wdiscute.starcatcher.fish.Rarity;
import com.wdiscute.starcatcher.fish.SizeAndWeight;
import com.wdiscute.starcatcher.fish.Treasure;
import com.wdiscute.starcatcher.messageinabottle.message.Message;
import com.wdiscute.starcatcher.modifiers.Modifier;
import com.wdiscute.starcatcher.modifiers.catchmodifiers.AbstractCatchModifier;
import com.wdiscute.starcatcher.registry.SCDataAttachments;
import com.wdiscute.starcatcher.registry.SCDataComponents;
import com.wdiscute.starcatcher.registry.SCDataMaps;
import com.wdiscute.starcatcher.registry.SCItems;
import com.wdiscute.starcatcher.registry.fishrestrictions.AbstractFishRestriction;
import com.wdiscute.starcatcher.registry.fishrestrictions.CaughtLimitRestriction;
import com.wdiscute.starcatcher.registry.fishrestrictions.DaytimeRestriction;
import com.wdiscute.starcatcher.registry.fishrestrictions.LuckRestriction;
import com.wdiscute.starcatcher.registry.fishrestrictions.RarityCountRestriction;
import com.wdiscute.starcatcher.registry.fishrestrictions.WeatherRestriction;
import com.wdiscute.starcatcher.registry.items.StarcatcherFishingRodItem;
import com.wdiscute.starcatcher.tournament.Tournament;
import com.wdiscute.starcatcher.tournament.TournamentHandler;
import com.wdiscute.starcatcher.tournament.TournamentScoreSettings;
import com.wdiscute.utils.MaybeStack;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.LogicalSidedProvider;
import net.minecraftforge.fml.LogicalSide;
import net.minecraftforge.server.ServerLifecycleHooks;
import net.nikdo53.neobackports.extensions.IWithData;
import net.nikdo53.neobackports.io.components.DataComponentType;
import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.angler.Catches;
import com.pockyl.handson_fishing.angler.FishGuide;
import com.pockyl.handson_fishing.angler.FishTraits;
import com.pockyl.handson_fishing.compat.Aquaculture;
import com.pockyl.handson_fishing.compat.CatchEffects;
import com.pockyl.handson_fishing.compat.CatchPool;
import com.pockyl.handson_fishing.compat.LandedCatch;
import com.pockyl.handson_fishing.compat.Starcatcher;
import com.pockyl.handson_fishing.compat.Tide;
import com.pockyl.handson_fishing.rod.RodData;
import com.pockyl.handson_fishing.rod.RodSkins;
import com.pockyl.handson_fishing.rod.RodTackle;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * The only class that calls Starcatcher: reached through {@link com.pockyl.handson_fishing.compat.Starcatcher} only when it is
 * installed, so none of its classes is ever loaded without it. Its fish are a data pack registry ({@code starcatcher:fish}); the
 * chance of each for the spot is worked out as Starcatcher's own {@code FishApi.calculateChance}, with our float where its bob would
 * be, except that what is about the angler (catch limits, ranks caught, luck) reads the angler: its bob carries the player, ours
 * does not. What its hats, charms and potions do (its modifiers) is read as its data says it, each written back out by its own
 * codec, and said in our terms ({@link CatchEffects}).
 */
public final class StarcatcherBridge {
    private static final double GRAMS_PER_POUND = 453.59237D;
    /** A fish that guards a rod template brings it up one time in this many, a perfect catch always. */
    private static final int TEMPLATE_ODDS = 4;
    /** What Starcatcher's chance gives for a fish that cannot come there at all. */
    private static final int IMPOSSIBLE = -9999;
    /** Starcatcher's moon phases by Minecraft's number (0 the full moon). */
    private static final List<String> MOON_PHASES = List.of("full_moon", "waning_gibbous", "third_quarter", "waning_crescent",
            "new_moon", "waxing_crescent", "first_quarter", "waxing_gibbous");

    /** Starcatcher 6's restrictions about the angler, by class name (5.x has no such classes): its quests' hooks and bobbers ask them. */
    private static final Set<String> ANGLER_RESTRICTIONS = Set.of("AdvancementRestriction", "CaughtFishRestriction", "ScoreRestriction");
    /** Where Starcatcher 6 keeps what is inside one of its puzzle boxes, in the item's tag. */
    private static final String BOX_TREASURE = com.wdiscute.starcatcher.Starcatcher.MOD_ID + ":mora_jai_treasure";

    /** Our weights from Starcatcher's sizes, for the registry they were read from (a new one on each reload and login). */
    private static volatile Sizes sizes = new Sizes(null, Map.of());

    private record Sizes(@Nullable Object source, Map<Item, FishTraits.Weights> weights) {
    }

    /**
     * The entry each stack of a roll was made for, until it is landed: several entries may give one item, and a creature that
     * comes out of the water comes only for a catch of Starcatcher's own roll.
     */
    private static final Map<ItemStack, FishProperties> ROLLED = Collections.synchronizedMap(new WeakHashMap<>());

    /**
     * Its modifiers that mean something on our rod, by the path of their type: the rest are about its minigame's wheel (the
     * handle, the sweet spots, the penalties), its own bob or its treasure chest, which went with its rods.
     */
    private static final Set<String> APPLIED = Set.of("extra_base_catch", "extra_golden_chance", "cancel_golden", "hide_catch",
            "adjust_lure_time", "adjust_hp", "ignore_daytime_restrictions", "ignore_weather_restrictions", "restricted_rarities",
            "allowed_rarities", "new_catch_increase", "roll_percentile", "boost_throw_speed", "extra_exp_based_on_performance",
            "force_select_fish_from_entry", "adjust_handle_speed", "adjust_decay_rate", "adjust_penalty_rate", "never_lose");
    /** Its buckets a fish caught alive comes home in. */
    @SuppressWarnings("removal")
    private static final ResourceLocation BUCKET = new ResourceLocation(com.wdiscute.starcatcher.Starcatcher.MOD_ID, "starcaught_bucket");
    @SuppressWarnings("removal")
    private static final ResourceLocation LAVA_BUCKET = new ResourceLocation(com.wdiscute.starcatcher.Starcatcher.MOD_ID, "starcaught_lava_bucket");
    /** The most a worn thing lengthens or shortens the wait and the fight, and speeds the cast and the reel. */
    private static final float MOST = 4.0F;
    private static final float FASTEST_CAST = 1.6F;
    private static final float FASTEST_REEL = 1.5F;

    private StarcatcherBridge() {
    }

    /**
     * Starcatcher's catches of the kinds {@code takes} for the place of {@code tackle} (water, lava, or the air a cloud float hangs
     * in), each by its chance there with our bait as its bait, read once for a bite. Every entry of its fish list: its fish, and its
     * shells, boots and weeds, which come as a snag. Fish Tide knows come as Tide's, Aquaculture's from vanilla's table. What the
     * angler wears counts: ranks kept away, kinds not yet caught sooner, the hour and weather not asked. Its fish of the day comes
     * that many times more often, as its own pool has it.
     */
    public static CatchPool pool(Entity tackle, Player angler, ItemStack rod, ItemStack bait, Predicate<Item> takes) {
        Level level = tackle.level();
        ItemStack baited = baited(rod, bait);
        CatchEffects worn = Starcatcher.effects(angler, ItemStack.EMPTY);
        Day day = day(level, angler);
        RandomSource random = level.getRandom();
        // What its hooks and baits do to the catch, done here as its modifiers do it for its bob: kinds not in the guide more often,
        // and the hour and weather not asked.
        int newKinds = StarcatcherTackle.newKinds(RodTackle.hookStack(rod).getItem(), bait.getItem()) + worn.newKinds();
        Set<ResourceLocation> caught = newKinds > 0 ? FishingGuideAttachment.getFishesCaught(angler).keySet() : Set.of();
        boolean anyWeather = StarcatcherTackle.anyWeather(bait.getItem());
        boolean anyHour = anyWeather || random.nextFloat() < worn.anyHour();
        anyWeather |= random.nextFloat() < worn.anyWeather();
        CatchPool.Builder pool = new CatchPool.Builder();
        for (FishProperties fp : FishApi.getFishes(level)) {
            Item kind = fp.catchInfo().fish().toItem();
            if (kind == null || kind == Items.AIR || !takes.test(kind) || !worn.takes(fp.rarity().getSerializedName())
                    || BuiltInRegistries.ITEM.getKey(kind).getNamespace().equals(Aquaculture.MOD_ID)
                    || Tide.weights(kind) != null && !Tide.vanillaFish(kind)) {
                continue;
            }
            int chance;
            try {
                chance = chance(fp, tackle, angler, level, baited, anyHour, anyWeather);
            } catch (RuntimeException e) {
                // A restriction that needs Starcatcher's own bob: not for ours.
                continue;
            }
            if (newKinds > 0 && chance > 0 && !caught.contains(FishApi.getKey(level, fp))) {
                // Starcatcher puts a new kind that many more times in its pool, where each kind is in it as often as its chance.
                chance += newKinds;
            }
            if (chance > 0 && day.is(fp)) {
                // Its fish of the day: its place in the pool, new-kind bonus and all, taken that many times.
                chance *= day.weight();
            }
            pool.add(chance, () -> rolled(fp, kind));
        }
        return pool.build();
    }

    /**
     * What Starcatcher gives before any fish, for one bite: the first of its trophies, secrets and extras the angler has earned
     * and the place allows (as its own roll takes them first), else what a worn thing calls up, else, now and then, a message in a
     * bottle another player threw in this dimension. Empty when none comes.
     */
    public static ItemStack first(Entity tackle, Player angler, ItemStack rod, ItemStack bait) {
        Level level = tackle.level();
        ItemStack baited = baited(rod, bait);
        for (FishProperties fp : FishApi.getNonFishes(level)) {
            Item kind = fp.catchInfo().fish().toItem();
            if (kind == null || kind == Items.AIR) {
                continue;
            }
            try {
                if (chance(fp, tackle, angler, level, baited, false, false) > 0) {
                    return rolled(fp, kind);
                }
            } catch (RuntimeException e) {
                // A restriction that needs Starcatcher's own bob: not for ours.
            }
        }
        Registry<FishProperties> registry = FishApi.getRegistry(level);
        float bottles = 0.0F;
        List<Modifier> modifiers = new ArrayList<>(Modifier.getModifiers(angler));
        modifiers.addAll(Modifier.getDefaultCatchModifiers());
        for (Modifier modifier : modifiers) {
            JsonObject json = json(modifier);
            String type = type(json);
            if (type.equals("force_select_fish_from_entry") && level.getRandom().nextFloat() <= number(json, "chance", 1.0F)) {
                ResourceLocation id = ResourceLocation.tryParse(json.has("entry") ? json.get("entry").getAsString() : "");
                FishProperties fp = id == null ? null : registry.get(id);
                Item kind = fp == null ? null : fp.catchInfo().fish().toItem();
                if (kind != null && kind != Items.AIR) {
                    return rolled(fp, kind);
                }
            } else if (type.equals("fish_messages")) {
                bottles = Math.max(bottles, number(json, "chance", 0.0F));
            }
        }
        return bottle(tackle, angler, bottles);
    }

    /** A message in a bottle of this dimension, not the angler's own, with {@code chance}; it leaves the sea when it is landed. */
    private static ItemStack bottle(Entity tackle, Player angler, float chance) {
        if (!(tackle.level() instanceof ServerLevel server) || chance <= 0.0F || server.getRandom().nextFloat() > chance) {
            return ItemStack.EMPTY;
        }
        ResourceLocation dimension = server.dimension().location();
        List<Message> waiting = MessagesSavedData.get(server).getMessages().stream()
                .filter(message -> message.dimension().equals(dimension) && !message.sender().equals(angler.getUUID())).toList();
        if (waiting.isEmpty()) {
            return ItemStack.EMPTY;
        }
        ItemStack bottle = new ItemStack(SCItems.MESSAGE_IN_A_BOTTLE.get());
        SCDataComponents.set(bottle, SCDataComponents.MESSAGE, waiting.get(server.getRandom().nextInt(waiting.size())));
        return bottle;
    }

    /** The rod as Starcatcher's restrictions read it: our bait in its bait slot. */
    private static ItemStack baited(ItemStack rod, ItemStack bait) {
        ItemStack baited = rod.copy();
        SCDataComponents.set(baited, SCDataComponents.BAIT, bait.isEmpty() ? MaybeStack.EMPTY : new MaybeStack(bait.copy()));
        return baited;
    }

    /**
     * One of an entry's catch as its data gives it (a message in a bottle carries its message), remembered as that entry's until
     * it is landed.
     */
    private static ItemStack rolled(FishProperties fp, Item kind) {
        ItemStack given = fp.catchInfo().fish().toStack();
        ItemStack stack = given.is(kind) ? given.copyWithCount(1) : new ItemStack(kind);
        ROLLED.put(stack, fp);
        return stack;
    }

    /**
     * Starcatcher's chance of a fish: its base chance with each restriction's say, stopped by the first that forbids it; the hour
     * not asked with {@code anyHour}, the weather with {@code anyWeather}.
     */
    private static int chance(FishProperties fp, Entity tackle, Player angler, Level level, ItemStack rod, boolean anyHour,
            boolean anyWeather) {
        int chance = fp.baseChance();
        for (AbstractFishRestriction restriction : fp.restrictions()) {
            if (anyHour && restriction instanceof DaytimeRestriction || anyWeather && restriction instanceof WeatherRestriction) {
                continue;
            }
            Entity who = aboutTheAngler(restriction) ? angler : tackle;
            int add = restriction.adjustChance(chance, level, fp, who, rod, AbstractFishRestriction.Context.FISHING);
            if (add == IMPOSSIBLE) {
                return 0;
            }
            chance += add;
        }
        return chance;
    }

    /** Whether a restriction asks about the angler (what was caught, luck), not about the place. */
    private static boolean aboutTheAngler(AbstractFishRestriction restriction) {
        return restriction instanceof CaughtLimitRestriction || restriction instanceof RarityCountRestriction
                || restriction instanceof LuckRestriction || ANGLER_RESTRICTIONS.contains(restriction.getClass().getSimpleName());
    }

    /**
     * What the angler wears, carries as a charm and has drunk does on our rod ({@link CatchEffects}): Starcatcher's own list for
     * the player (armour, curios, its attachment, potion effects by their level), with its settings' own golden chances, and the
     * golden chances of its hook, bobber and bait on {@code rod} (empty: none; the rest of what those do is in our stats).
     */
    public static CatchEffects effects(Player angler, ItemStack rod) {
        Worn worn = new Worn();
        Modifier.getModifiers(angler).forEach(modifier -> worn.take(modifier, false));
        Modifier.getDefaultCatchModifiers().forEach(modifier -> worn.take(modifier, true));
        if (!rod.isEmpty() && !RodData.hasLure(rod)) {
            for (ItemStack part : List.of(RodTackle.hookStack(rod), RodTackle.bobber(rod), RodTackle.bait(rod))) {
                if (!part.isEmpty()) {
                    Modifier.getModifiers(part).forEach(modifier -> worn.take(modifier, true));
                }
            }
        }
        return worn.build();
    }

    /**
     * Starcatcher's fish of the day as its modifier makes it count (in its default list, or worn): that many times its place in the
     * pool and its own golden chance; none without the modifier.
     */
    private static Day day(Level level, Player angler) {
        FishProperties fish = FishOfTheDay.getFP(level);
        int weight = 1;
        float golden = 0.0F;
        boolean counts = false;
        if (fish != null) {
            List<Modifier> modifiers = new ArrayList<>(Modifier.getModifiers(angler));
            modifiers.addAll(Modifier.getDefaultCatchModifiers());
            for (Modifier modifier : modifiers) {
                JsonObject json = json(modifier);
                if (type(json).equals("fish_of_the_day")) {
                    counts = true;
                    weight = Math.max(weight, (int) number(json, "weight_multiplier", 5.0F));
                    golden = Math.max(golden, number(json, "golden_chance", 0.1F));
                }
            }
        }
        return counts ? new Day(fish, weight, golden) : Day.NONE;
    }

    /** Its fish of the day: the entry, how many times its place in the pool, its golden chance. */
    private record Day(@Nullable FishProperties fish, int weight, float golden) {
        static final Day NONE = new Day(null, 1, 0.0F);

        boolean is(FishProperties fp) {
            return fish != null && fish.equals(fp);
        }
    }

    /** Its modifiers summed up in our terms. */
    private static final class Worn {
        private int extraFish;
        private int extraFishPerfect;
        private final List<CatchEffects.Golden> golden = new ArrayList<>();
        private boolean noGolden;
        private float seen = 1.0F;
        private float wait = 1.0F;
        private float stamina = 1.0F;
        private float hourAsked = 1.0F;
        private float weatherAsked = 1.0F;
        private final Set<String> noRarities = new HashSet<>();
        @Nullable
        private Set<String> onlyRarities;
        private int newKinds;
        private int weighings;
        private float cast = 1.0F;
        private boolean extraExperience;
        private float reel = 1.0F;
        private float slack = 1.0F;
        private float tearing = 1.0F;
        private boolean neverLost;

        /** {@code goldenOnly}: of this modifier only what it says of golden catches counts. */
        void take(Modifier modifier, boolean goldenOnly) {
            JsonObject json = json(modifier);
            String type = type(json);
            switch (type) {
                case "extra_golden_chance" ->
                        golden.add(new CatchEffects.Golden(number(json, "weight", 0.0F), flag(json, "only_for_perfect_catch")));
                case "cancel_golden" -> noGolden = true;
                default -> {
                    if (!goldenOnly) {
                        worn(type, json);
                    }
                }
            }
        }

        private void worn(String type, JsonObject json) {
            switch (type) {
                case "extra_base_catch" -> {
                    int count = Math.max(0, (int) number(json, "count", 0.0F));
                    if (flag(json, "only_for_perfect_catch")) {
                        extraFishPerfect += count;
                    } else {
                        extraFish += count;
                    }
                }
                case "hide_catch" -> seen *= 1.0F - Mth.clamp(number(json, "weight", 0.0F), 0.0F, 1.0F);
                // Its wait runs between a least and a most: ours is one number, their middle.
                case "adjust_lure_time" ->
                        wait *= (number(json, "min_ticks_multiplier", 1.0F) + number(json, "max_ticks_multiplier", 1.0F)) / 2.0F;
                // Its minigame's fish has that much to reel in: ours has that much stamina.
                case "adjust_hp" -> stamina *= number(json, "multiplier", 1.0F);
                case "ignore_daytime_restrictions" -> hourAsked *= 1.0F - Mth.clamp(number(json, "weight", 0.0F), 0.0F, 1.0F);
                case "ignore_weather_restrictions" -> weatherAsked *= 1.0F - Mth.clamp(number(json, "weight", 0.0F), 0.0F, 1.0F);
                case "restricted_rarities" -> noRarities.addAll(strings(json, "rarities"));
                case "allowed_rarities" -> {
                    Set<String> allowed = new HashSet<>(strings(json, "rarities"));
                    if (onlyRarities == null) {
                        onlyRarities = allowed;
                    } else {
                        onlyRarities.retainAll(allowed);
                    }
                }
                case "new_catch_increase" -> newKinds += Math.max(0, (int) number(json, "increase", 0.0F));
                case "roll_percentile" -> weighings += Math.max(0, (int) number(json, "rolls", 0.0F));
                case "boost_throw_speed" -> cast *= number(json, "multiplier", 1.0F);
                case "extra_exp_based_on_performance" -> extraExperience = true;
                // Its wheel's handle: our reel's.
                case "adjust_handle_speed" -> reel *= number(json, "multiplier", 1.0F);
                // How fast its fish swims away while the wheel is left alone: how soon ours throws the hook off a slack line.
                case "adjust_decay_rate" -> slack *= number(json, "multiplier", 1.0F);
                // What a miss costs on its wheel: what forcing the reel against the slipping drag costs on ours.
                case "adjust_penalty_rate" -> tearing *= number(json, "multiplier", 1.0F);
                case "never_lose" -> neverLost = true;
                default -> {
                }
            }
        }

        CatchEffects build() {
            // The cast is a speed: twice the speed is four times as far, so the root; our line's length ends it anyway.
            float throwing = Mth.clamp((float) Math.sqrt(Math.max(0.0F, cast)), 1.0F / FASTEST_CAST, FASTEST_CAST);
            return new CatchEffects(extraFish, extraFishPerfect, List.copyOf(golden), noGolden, 1.0F - seen,
                    Mth.clamp(wait, 1.0F / MOST, MOST), Mth.clamp(stamina, 1.0F / MOST, MOST), 1.0F - hourAsked, 1.0F - weatherAsked,
                    Set.copyOf(noRarities), onlyRarities == null ? Set.of() : Set.copyOf(onlyRarities), newKinds, Math.min(weighings, 8),
                    throwing, extraExperience, Mth.clamp(reel, 1.0F / FASTEST_REEL, FASTEST_REEL), Mth.clamp(slack, 1.0F / MOST, MOST),
                    Mth.clamp(tearing, 1.0F / MOST, MOST), neverLost);
        }
    }

    /**
     * For each line of Starcatcher's own list of what a stack does (the lines under its heading, in its order), whether it holds on
     * our rod. Client only: its descriptions are made of the client's language.
     */
    public static List<Boolean> appliedLines(ItemStack stack, boolean shift) {
        List<Boolean> lines = new ArrayList<>();
        List<Modifier> modifiers = new ArrayList<>(Modifier.getModifiers(stack));
        // A potion, a splash or lingering one and a tipped arrow list what their effects do, once for each level.
        for (MobEffectInstance effect : PotionUtils.getMobEffects(stack)) {
            @SuppressWarnings("unchecked")
            List<Modifier> ofEffect = ((IWithData<MobEffect>) BuiltInRegistries.MOB_EFFECT.wrapAsHolder(effect.getEffect()))
                    .getData(SCDataMaps.EFFECT_MODIFIERS);
            for (int level = 0; ofEffect != null && level <= effect.getAmplifier(); level++) {
                modifiers.addAll(ofEffect);
            }
        }
        for (Modifier modifier : modifiers) {
            boolean applies = APPLIED.contains(type(json(modifier)));
            for (Object line : description(modifier, shift)) {
                String text = line instanceof Component component ? component.getString() : "";
                if (!text.equals("hide") && !text.isEmpty()) {
                    lines.add(applies);
                }
            }
        }
        return lines;
    }

    /**
     * The lines a modifier describes itself with. Asked by name: its interface mentions its tooltip library, which is not among
     * what this is compiled against.
     */
    private static List<?> description(Modifier modifier, boolean shift) {
        try {
            Object lines = Modifier.class.getMethod("getDescription", boolean.class).invoke(modifier, shift);
            return lines instanceof List<?> list ? list : List.of();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** A modifier as its data says it (written out by its own codec: its fields are private); an empty object when it cannot be. */
    private static JsonObject json(Modifier modifier) {
        try {
            return Modifier.CODEC.encodeStart(JsonOps.INSTANCE, modifier).result().filter(JsonElement::isJsonObject)
                    .map(JsonElement::getAsJsonObject).orElseGet(JsonObject::new);
        } catch (RuntimeException e) {
            return new JsonObject();
        }
    }

    /** The path of a modifier's type, "" without one. */
    private static String type(JsonObject json) {
        ResourceLocation id = json.has("type") ? ResourceLocation.tryParse(json.get("type").getAsString()) : null;
        return id == null ? "" : id.getPath();
    }

    private static float number(JsonObject json, String field, float otherwise) {
        JsonElement value = json.get(field);
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber() ? value.getAsFloat() : otherwise;
    }

    private static boolean flag(JsonObject json, String field) {
        JsonElement value = json.get(field);
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isBoolean() && value.getAsBoolean();
    }

    /** Starcatcher's fish registry as it is now: a new one after each reload and login (the client's is the server's, synced). */
    @Nullable
    public static Object source() {
        return registry();
    }

    /**
     * Starcatcher's fish our rod can catch, for the journal: those {@link #pool} takes (its fish entries of {@code #minecraft:fishes},
     * not Aquaculture's, not vanilla's, not the ones Tide knows) of water, lava (on a lava-proof hook) or the air (on its cloud bobber).
     * Each with its place as its guide puts it (a lone biome's name, its own words for lakes or caves and for heights other than the
     * surface) mapped onto ours, and the hours, weather and moon it wants. The restrictions are read as their data says them (each
     * written back out by its own codec): their fields are private.
     */
    public static List<FishGuide.Entry> journal() {
        Registry<FishProperties> registry = registry();
        if (registry == null) {
            return List.of();
        }
        List<FishGuide.Entry> entries = new ArrayList<>();
        Set<Item> seen = new HashSet<>();
        // By id, so the server and every client list them alike.
        List<ResourceLocation> ids = new ArrayList<>(registry.keySet());
        ids.sort(null);
        for (ResourceLocation id : ids) {
            FishProperties fp = registry.get(id);
            if (fp == null || fp.catchInfo().fishEntryType() != CatchInfo.FishEntryType.FISH) {
                continue;
            }
            Item kind = fp.catchInfo().fish().toItem();
            if (kind == null || kind == Items.AIR || seen.contains(kind) || !new ItemStack(kind).is(ItemTags.FISHES)) {
                continue;
            }
            String namespace = BuiltInRegistries.ITEM.getKey(kind).getNamespace();
            if (namespace.equals(Aquaculture.MOD_ID) || namespace.equals("minecraft") || Tide.weights(kind) != null) {
                continue;
            }
            try {
                FishGuide.Entry entry = entry(kind, fp);
                if (entry != null) {
                    entries.add(entry);
                    seen.add(kind);
                }
            } catch (RuntimeException e) {
                // One odd entry (another mod's data) stays out of the book; the rest of Starcatcher's fish are still listed.
            }
        }
        return entries;
    }

    /** A fish's entry from its restrictions; null when it lives neither in water, nor in lava, nor in the air. */
    @Nullable
    private static FishGuide.Entry entry(Item kind, FishProperties fp) {
        StringBuilder words = new StringBuilder();
        List<String> places = new ArrayList<>();
        List<String> when = new ArrayList<>();
        for (AbstractFishRestriction restriction : fp.restrictions()) {
            JsonObject json = AbstractFishRestriction.ABSTRACT_PROCESSOR_CODEC.encodeStart(JsonOps.INSTANCE, restriction).result()
                    .filter(JsonElement::isJsonObject).map(JsonElement::getAsJsonObject).orElse(null);
            if (json == null || !json.has("type")) {
                continue;
            }
            ResourceLocation typeId = ResourceLocation.tryParse(json.get("type").getAsString());
            String type = typeId == null ? "" : typeId.getPath();
            String override = json.has("translation_override") ? json.get("translation_override").getAsString() : "";
            boolean named = !override.isEmpty() && !override.equals("hide");
            String word = null;
            switch (type) {
                case "fluid" -> {
                    List<String> fluids = strings(json, "fluids");
                    if (!fluids.contains("minecraft:water")) {
                        if (fluids.contains("minecraft:lava")) {
                            words.append(" lava");
                        } else if (fluids.contains("minecraft:empty")) {
                            // Its fish of the sky and the void, on the cloud bobber.
                            words.append(" void");
                        } else {
                            return null;
                        }
                    }
                }
                case "biome" -> {
                    List<String> biomes = strings(json, "biomes");
                    biomes.forEach(biome -> words.append(' ').append(biome));
                    words.append(' ').append(override);
                    if (named) {
                        places.add(0, override);
                    } else if (biomes.size() == 1 && !biomes.get(0).startsWith("#")) {
                        ResourceLocation biome = ResourceLocation.tryParse(biomes.get(0));
                        if (biome != null) {
                            places.add(0, "biome." + biome.getNamespace() + "." + biome.getPath());
                        }
                    }
                }
                case "elevation_restriction" -> {
                    words.append(' ').append(override);
                    if (named && !override.endsWith(".surface")) {
                        places.add(override);
                    }
                }
                case "daytime_restriction" -> {
                    List<long[]> ranges = new ArrayList<>();
                    if (json.get("ranges") instanceof JsonArray array) {
                        for (JsonElement range : array) {
                            JsonObject span = range.getAsJsonObject();
                            ranges.add(new long[] {span.get("min").getAsLong(), span.get("max").getAsLong()});
                        }
                    }
                    word = FishGuide.hoursOf(tick -> ranges.stream().anyMatch(span -> span[0] <= span[1]
                            ? tick >= span[0] && tick <= span[1] : tick >= span[0] || tick <= span[1]));
                }
                case "weather_restriction" -> {
                    String weather = json.has("weather") ? json.get("weather").getAsString() : "";
                    word = weather.equals("rain") ? "rain" : weather.equals("thunder") ? "storm" : weather.equals("clear") ? "clear" : null;
                }
                case "moon_phase" -> {
                    List<Integer> phases = new ArrayList<>();
                    for (String phase : strings(json, "allowed_phases")) {
                        phases.add(MOON_PHASES.indexOf(phase));
                    }
                    word = phases.contains(-1) ? "moons" : FishGuide.moonOf(phases);
                }
                default -> {
                }
            }
            if (word != null && !when.contains(word)) {
                when.add(word);
            }
        }
        return new FishGuide.Entry(kind, FishGuide.habitatOf(words.toString()), List.copyOf(places), List.copyOf(when));
    }

    private static List<String> strings(JsonObject json, String field) {
        List<String> values = new ArrayList<>();
        if (json.get(field) instanceof JsonArray array) {
            array.forEach(value -> values.add(value.getAsString()));
        }
        return values;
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
        // Only what fights as a fish is weighed: its trophies and boots have sizes in its data too.
        FishTraits.Weights weights = known.weights().get(kind);
        return weights != null && new ItemStack(kind).is(ItemTags.FISHES) ? weights : null;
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
     * A catch landed on our rod, as Starcatcher lands its own: its size, weight, rank and rarity on the item (when its settings keep
     * them on items), the catch in the angler's guide (entry, counts, the toast), its statistics and the score of the tournaments
     * the angler is in. A golden catch by its chances (the fish that was fought alone). A fish caught with a bucket on the hook
     * goes into the bucket alive, as its own rod has it. A message in a bottle leaves the sea and is kept among the angler's. An
     * entry that is a creature (its creeper) comes out of the water at {@code at} and is no item. Catches it does not know pass.
     *
     * @param first whether this is the catch that was fought (a second fish of a double hook is neither golden nor bucketed)
     */
    public static LandedCatch landed(ServerPlayer angler, ItemStack rod, ItemStack fish, Vec3 at, int ticks, boolean perfect, boolean first) {
        Level level = angler.level();
        FishProperties rolled = ROLLED.remove(fish);
        if (rolled == null && fish.is(SCItems.MESSAGE_IN_A_BOTTLE.get()) && SCDataComponents.has(fish, SCDataComponents.MESSAGE)) {
            // A player's message (those of its data are entries, counted below as any catch of its roll).
            bottleLanded(angler, SCDataComponents.get(fish, SCDataComponents.MESSAGE));
            return LandedCatch.NONE;
        }
        FishProperties fp = rolled != null ? rolled : of(level, fish.getItem());
        if (fp == null) {
            return LandedCatch.NONE;
        }
        // Starcatcher adds the fish-caught statistic for its fish entries only (not trophies, secrets or messages).
        boolean isFish = fp.catchInfo().fishEntryType() == CatchInfo.FishEntryType.FISH;
        ResourceLocation key = FishApi.getKey(level, fp);
        if (fp.catchInfo().alwaysSpawnEntity()) {
            if (rolled == null) {
                // The same item from another table (a head as treasure): only Starcatcher's own roll is the creature.
                return LandedCatch.NONE;
            }
            Entity creature = fp.catchInfo().entityToSpawn().value().create(level);
            if (creature == null) {
                return LandedCatch.NONE;
            }
            creature.moveTo(at.x, at.y, at.z, angler.getYRot() + 180.0F, 0.0F);
            level.addFreshEntity(creature);
            boolean counted = award(angler, fp, key, Math.max(1, ticks), 50.0F, false, false);
            Starcatcher.attempt("its guide as a gift", () -> giveGuide(angler));
            return new LandedCatch(isFish && counted, null, true);
        }
        CatchEffects worn = Starcatcher.effects(angler, rod);
        boolean golden = first && isFish && golden(fp, angler, worn, perfect);
        double weight = Catches.weight(fish);
        float percentile = 50.0F;
        if (weight > 0.0D) {
            float grams = (float) (weight * GRAMS_PER_POUND);
            float rank = percentile(fp.sizeWeight(), grams);
            percentile = rank;
            if (isFish && fp.hasGuideEntry()) {
                Starcatcher.attempt("a catch's size and weight", () -> keepOnItem(fish, fp, grams, rank, golden));
            }
        }
        boolean counted = award(angler, fp, key, Math.max(1, ticks), percentile, perfect, golden);
        if (isFish && worn.extraExperience()) {
            // Its own: the fish's rank times how well the minigame went; ours: times the fish's stars.
            angler.giveExperiencePoints(fp.rarity().getXp() * Mth.clamp(Catches.stars(fish), 1, Catches.MAX_STARS) + 1);
        }
        Starcatcher.attempt("its guide as a gift", () -> giveGuide(angler));
        ItemStack bait = RodData.hasLure(rod) ? ItemStack.EMPTY : RodTackle.bait(rod);
        ItemStack bucket = first && isFish && !golden && bait.is(Items.BUCKET) ? bucketed(fp, fish) : null;
        return new LandedCatch(isFish && counted, bucket, false);
    }

    /** The catch's size, weight, rank and rarity on the item, when Starcatcher's settings keep them there. */
    private static void keepOnItem(ItemStack fish, FishProperties fp, float grams, float percentile, boolean golden) {
        if (SCConfig.SAVE_DATA_TO_ITEMS.get()) {
            SCDataComponents.set(fish, SCDataComponents.CAUGHT_FISH_INFO, new CaughtFishInfo(
                    fp.sizeWeight().getSizeForPercentile(percentile), grams, percentile, golden ? Rarity.GOLDEN : fp.rarity()));
        }
    }

    /**
     * The catch as Starcatcher counts its own once it is landed: in the angler's guide (entry, counts, the toast), in the score of the
     * tournaments the angler is in, then what its modifiers do with a caught fish (its team sharing gives the entry to the angler's
     * teammates). Each on its own, so one that fails takes nothing from the others or from the catch itself. Whether the guide has it
     * (and with it Starcatcher's fish-caught statistic).
     */
    private static boolean award(ServerPlayer angler, FishProperties fp, @Nullable ResourceLocation key, int ticks, float percentile,
            boolean perfect, boolean golden) {
        boolean counted = Starcatcher.attempt("a catch in its guide",
                () -> StarcatcherCalls.award(fp, key, angler, ticks, percentile, perfect, golden));
        Starcatcher.attempt("a catch in its tournaments",
                () -> TournamentHandler.addScore(angler.getServer(), angler.getUUID(), fp, key, perfect, percentile, ticks));
        Starcatcher.attempt("what its modifiers do with a catch", () -> modifiersCaught(angler, fp, key, ticks, percentile, perfect, golden));
        return counted;
    }

    private static void modifiersCaught(ServerPlayer angler, FishProperties fp, @Nullable ResourceLocation key, int ticks, float percentile,
            boolean perfect, boolean golden) {
        List<AbstractCatchModifier> modifiers = new ArrayList<>(Modifier.getCatchModifiers(angler));
        modifiers.addAll(Modifier.getDefaultCatchModifiers());
        for (AbstractCatchModifier modifier : modifiers) {
            try {
                // Its own bob goes with the call; there is none of its on our rod, and its own modifiers do not need it here.
                StarcatcherCalls.fishCaught(modifier, angler, fp, key, ticks, percentile, perfect, golden);
            } catch (RuntimeException e) {
                // One that needs its bob: not for ours.
            }
        }
    }

    /**
     * Whether this catch is golden, as Starcatcher rolls it: each chance of what is worn, of the tackle and of its settings on its
     * own (those for perfect catches on a perfect one), and its fish of the day's, never a kind already caught golden (unless its
     * settings allow it again, or it is the fish of the day) or without a guide entry.
     */
    private static boolean golden(FishProperties fp, Player angler, CatchEffects worn, boolean perfect) {
        if (worn.noGolden() || !FishCaughtCounter.canCatchGolden(fp, angler)) {
            return false;
        }
        RandomSource random = angler.getRandom();
        Day day = day(angler.level(), angler);
        if (day.is(fp) && random.nextFloat() < day.golden()) {
            return true;
        }
        for (CatchEffects.Golden chance : worn.golden()) {
            if ((perfect || !chance.perfectOnly()) && random.nextFloat() < chance.chance()) {
                return true;
            }
        }
        return false;
    }

    /**
     * The bucket a fish caught alive comes home in, as Starcatcher's own rod fills it: its own bucket holding the very fish (weight,
     * size and all) for the fish it can bucket, the entry's bucket for another mod's (vanilla's cod bucket); null when the entry
     * has none.
     */
    @Nullable
    private static ItemStack bucketed(FishProperties fp, ItemStack fish) {
        ItemStack entrys = fp.catchInfo().bucketedFish().toStack();
        if (entrys.isEmpty()) {
            return null;
        }
        if (fish.is(SCTags.BUCKETABLE_FISHES)) {
            // Its own choice of bucket (a fish that fire does not hurt goes into its lava bucket), by the buckets' ids: its bucket
            // class mentions its tooltip library, which is not among what this is compiled against.
            ItemStack bucket = new ItemStack(BuiltInRegistries.ITEM.get(fish.getItem().isFireResistant() ? LAVA_BUCKET : BUCKET));
            if (bucket.isEmpty()) {
                return null;
            }
            SCDataComponents.set(bucket, SCDataComponents.BUCKETED_FISH, new MaybeStack(fish.copyWithCount(1)));
            return bucket;
        }
        return entrys.copy();
    }

    /** The message leaves the sea (another angler cannot fish it again) and is kept among those this angler caught. */
    private static void bottleLanded(ServerPlayer angler, @Nullable Message message) {
        if (message == null || !(angler.level() instanceof ServerLevel server)) {
            return;
        }
        sea(server).removeMessage(message);
        sea(server).setDirty();
        List<Message> mine = new ArrayList<>(SCDataAttachments.get(angler, SCDataAttachments.MESSAGES_CAUGHT));
        mine.add(message);
        SCDataAttachments.set(angler, SCDataAttachments.MESSAGES_CAUGHT, mine);
    }

    /**
     * The messages at sea of a world, safe to change: read back from the world's files Starcatcher keeps them in a list that cannot
     * be changed (taking one out, or throwing one in, fails from then on), so such a sea is put back with a list that can.
     */
    private static MessagesSavedData sea(ServerLevel level) {
        MessagesSavedData sea = MessagesSavedData.get(level);
        List<Message> messages = sea.getMessages();
        if (messages instanceof ArrayList) {
            return sea;
        }
        MessagesSavedData mended = new MessagesSavedData(new ArrayList<>(messages));
        mended.setDirty();
        level.getDataStorage().set(MessagesSavedData.NAME, mended);
        return mended;
    }

    /**
     * The rod template kept as this fish's treasure in its data (nine of its fish have one, won only on its minigame's treasure bar):
     * with a perfect catch always, else one time in {@link #TEMPLATE_ODDS}. Starcatcher 6 has it shut in a puzzle box: on our rod the
     * template itself comes, as from 5.x. Its other treasure is vanilla's, which our roll has.
     */
    public static ItemStack template(ServerPlayer angler, ItemStack fish, boolean perfect) {
        FishProperties fp = of(angler.level(), fish.getItem());
        if (fp == null) {
            return ItemStack.EMPTY;
        }
        Registry<FishProperties> entries = angler.level().registryAccess().registryOrThrow(com.wdiscute.starcatcher.Starcatcher.FISH_REGISTRY_KEY);
        @SuppressWarnings("unchecked")
        Treasure treasure = ((IWithData<FishProperties>) entries.wrapAsHolder(fp)).getData(SCDataMaps.TREASURE);
        if (treasure == null) {
            return ItemStack.EMPTY;
        }
        List<ItemStack> templates = treasure.stacks().stream().flatMap(entry -> unboxed(entry.stack().toStack()).stream())
                .filter(stack -> RodSkins.of(stack) != null).toList();
        if (templates.isEmpty() || !perfect && angler.getRandom().nextInt(TEMPLATE_ODDS) != 0) {
            return ItemStack.EMPTY;
        }
        return templates.get(angler.getRandom().nextInt(templates.size())).copy();
    }

    /** What is inside one of Starcatcher 6's puzzle boxes; any other stack as it is. */
    private static List<ItemStack> unboxed(ItemStack stack) {
        if (!stack.hasTag() || !(stack.getTag().get(BOX_TREASURE) instanceof ListTag inside)) {
            return List.of(stack);
        }
        List<ItemStack> stacks = new ArrayList<>();
        for (Tag one : inside) {
            // Each as its data has it: the item's id, the whole stack beside it.
            ResourceLocation id = one instanceof CompoundTag tag ? ResourceLocation.tryParse(tag.getString("identifier")) : null;
            if (id != null && BuiltInRegistries.ITEM.containsKey(id)) {
                stacks.add(new ItemStack(BuiltInRegistries.ITEM.get(id)));
            }
        }
        return stacks;
    }

    /** Starcatcher's entry for a kind (a fish entry first, then one with a guide entry), null when it has none. */
    @Nullable
    private static FishProperties of(Level level, Item kind) {
        FishProperties found = null;
        for (FishProperties fp : FishApi.getAllFPs(level)) {
            if (fp.catchInfo().fish().toItem() == kind && (found == null || better(fp, found))) {
                found = fp;
            }
        }
        return found;
    }

    private static boolean better(FishProperties one, FishProperties other) {
        boolean fish = one.catchInfo().fishEntryType() == CatchInfo.FishEntryType.FISH;
        boolean otherFish = other.catchInfo().fishEntryType() == CatchInfo.FishEntryType.FISH;
        return fish != otherFish ? fish : one.hasGuideEntry() && !other.hasGuideEntry();
    }

    /** The picture of a catch that does not show itself: Starcatcher's unknown fish. */
    public static ItemStack unknownCatch() {
        return new ItemStack(SCItems.UNKNOWN_FISH.get());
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

    /** For the tests: how many times Starcatcher's guide says this fish was caught. */
    public static int timesCaught(ServerPlayer angler, Item kind) {
        return inGuide(angler, kind) ? FishingGuideAttachment.getFishesCaught(angler)
                .get(FishApi.getKey(angler.level(), of(angler.level(), kind))).count() : 0;
    }

    /** Whether Starcatcher keeps its caught-fish info on this item (its tooltip shows the size and weight then). */
    public static boolean hasCaughtInfo(ItemStack fish) {
        return SCDataComponents.has(fish, SCDataComponents.CAUGHT_FISH_INFO);
    }

    /** For the tests: a stack that carries these modifiers itself, each as Starcatcher's data writes it. */
    public static ItemStack withModifiers(Item item, String... modifiers) {
        ItemStack stack = new ItemStack(item);
        List<Modifier> read = new ArrayList<>();
        for (String modifier : modifiers) {
            read.add(Modifier.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(modifier)).result().orElseThrow());
        }
        SCDataComponents.set(stack, SCDataComponents.MODIFIERS, read);
        return stack;
    }

    /** For the tests: the fish in one of Starcatcher's buckets, empty for any other stack. */
    public static ItemStack bucketedFish(ItemStack bucket) {
        MaybeStack fish = SCDataComponents.getOrDefault(bucket, SCDataComponents.BUCKETED_FISH, MaybeStack.EMPTY);
        return fish == null ? ItemStack.EMPTY : fish.toStack();
    }

    /** For the tests: whether Starcatcher keeps this fish as a golden catch (on the item). */
    public static boolean goldenOn(ItemStack fish) {
        return SCDataComponents.has(fish, SCDataComponents.CAUGHT_FISH_INFO)
                && SCDataComponents.get(fish, SCDataComponents.CAUGHT_FISH_INFO).rarity() == Rarity.GOLDEN;
    }

    /** For the tests: a message {@code sender} threw into the sea of {@code level}. */
    public static void throwMessage(ServerLevel level, UUID sender, String text) {
        MessagesSavedData sea = sea(level);
        sea.addMessage(new Message(sender, "Angler", List.of(text), level.dimension().location(), Message.BACKGROUND_OVERWORLD));
        sea.setDirty();
    }

    /** For the tests: the first line of the message in a bottle, "" for any other stack. */
    public static String messageText(ItemStack bottle) {
        Message message = SCDataComponents.has(bottle, SCDataComponents.MESSAGE) ? SCDataComponents.get(bottle, SCDataComponents.MESSAGE) : null;
        return message == null || message.text().isEmpty() ? "" : message.text().get(0);
    }

    /** For the tests: the sea of {@code level} emptied of messages. */
    public static void clearMessages(ServerLevel level) {
        MessagesSavedData sea = sea(level);
        List.copyOf(sea.getMessages()).forEach(sea::removeMessage);
        sea.setDirty();
    }

    /** For the tests: how many messages wait in the sea of {@code level}. */
    public static int messagesAtSea(ServerLevel level) {
        return MessagesSavedData.get(level).getMessages().size();
    }

    /** For the tests: the entry {@code id} of Starcatcher's registry counted as caught {@code times} by the angler. */
    public static void markCaught(ServerPlayer angler, ResourceLocation id, int times) {
        Map<ResourceLocation, FishCaughtCounter> caught = FishingGuideAttachment.getFishesCaught(angler);
        FishCaughtCounter counter = FishCaughtCounter.create(20, 50.0F, false, false, false);
        for (int i = 1; i < times; i++) {
            counter = StarcatcherCalls.updated(counter, 20, 50.0F);
        }
        caught.put(id, counter);
        FishingGuideAttachment.setFishesCaught(angler, caught);
    }

    /** For the tests: the ids of Starcatcher's fish with a guide entry, in their order. */
    public static List<ResourceLocation> fishEntries(Level level) {
        Registry<FishProperties> registry = FishApi.getRegistry(level);
        return registry.keySet().stream().sorted().filter(id -> {
            FishProperties fp = registry.get(id);
            return fp != null && fp.hasGuideEntry() && !fp.catchInfo().alwaysSpawnEntity()
                    && fp.catchInfo().fishEntryType() == CatchInfo.FishEntryType.FISH;
        }).toList();
    }

    /** For the tests: every id of Starcatcher's fish registry. */
    public static List<ResourceLocation> entries(Level level) {
        return List.copyOf(FishApi.getRegistry(level).keySet());
    }

    /** For the tests: whether the angler's guide counts this entry as caught. */
    public static boolean entryCaught(ServerPlayer angler, ResourceLocation id) {
        return FishingGuideAttachment.getFishesCaught(angler).containsKey(id);
    }

    /** For the tests: a tournament started now with the angler in it, every rank worth ten points, no bonus for size or a perfect catch. */
    public static Object startTournament(ServerPlayer angler) {
        Tournament tournament = Tournament.empty(UUID.randomUUID(), angler);
        tournament.scoreSettings = new TournamentScoreSettings(TournamentScoreSettings.Mode.COMPLEX, false, 10.0F, 10.0F, 10.0F, 10.0F,
                10.0F, 10.0F, 0.0F, 1.0F);
        tournament.durationInTicks = 72000L;
        TournamentHandler.startTournament(angler, tournament);
        return tournament;
    }

    /** For the tests: the angler's score in {@code tournament}, which is then called off. */
    public static float endTournament(Object tournament, ServerPlayer angler) {
        Tournament started = (Tournament) tournament;
        float score = 0.0F;
        for (Tournament.PlayerScore entry : started.playerScores) {
            if (entry.uuid.equals(angler.getUUID())) {
                score = entry.score;
            }
        }
        TournamentHandler.cancelTournament(angler.level(), started);
        return score;
    }

    /**
     * For the tests: Starcatcher's fish of the day made the entry of {@code kind} (none for an item it has no entry for), quietly (no
     * player is told); gives the one it was, for {@link #restoreFishOfTheDay}.
     */
    public static ResourceLocation makeFishOfTheDay(ServerLevel level, Item kind) {
        ResourceLocation before = FishOfTheDay.getKey(level);
        FishProperties fp = of(level, kind);
        ResourceLocation key = fp == null ? null : FishApi.getKey(level, fp);
        restoreFishOfTheDay(level, key == null ? com.wdiscute.starcatcher.Starcatcher.MISSINGNO : key);
        return before;
    }

    /** For the tests: Starcatcher's fish of the day set back to {@code key}. */
    public static void restoreFishOfTheDay(ServerLevel level, ResourceLocation key) {
        com.wdiscute.starcatcher.data.FishOfTheDaySavedData.get(level).set(FishOfTheDay.getNight(level), key);
    }

    /** For the tests: the weight in grams Starcatcher keeps on a fish item, below 0 when it keeps none. */
    public static double gramsOn(ItemStack fish) {
        return SCDataComponents.has(fish, SCDataComponents.CAUGHT_FISH_INFO) ? SCDataComponents.get(fish, SCDataComponents.CAUGHT_FISH_INFO).weight() : -1.0D;
    }
}
