package com.pockyl.handson_fishing.tackle;

import com.google.common.base.Suppliers;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.angler.AnglerProgress;
import com.pockyl.handson_fishing.angler.Catches;
import com.pockyl.handson_fishing.angler.FishTraits;
import com.pockyl.handson_fishing.compat.Aquaculture;
import com.pockyl.handson_fishing.compat.CatchPool;
import com.pockyl.handson_fishing.compat.CrabbersDelight;
import com.pockyl.handson_fishing.compat.Starcatcher;
import com.pockyl.handson_fishing.compat.Tide;
import com.pockyl.handson_fishing.compat.TideExtras;
import com.pockyl.handson_fishing.rod.HookKind;
import com.pockyl.handson_fishing.rod.RodData;
import com.pockyl.handson_fishing.rod.RodTackle;
import com.pockyl.handson_fishing.rod.Stat;
import com.pockyl.handson_fishing.rod.Tackle;
import com.pockyl.handson_fishing.rod.TackleStats;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * What comes to the hook, and how heavy a fish of it is. The catch is vanilla's fishing table as it is, with whatever other mods
 * put in it (Aquaculture its fish and junk, at load, its biome choice in its data): rolled at the hook with the rod's luck; with
 * Tide, a fish of vanilla's is rolled again among Tide's fish of the spot ({@link Tide#reroll}), then with Starcatcher among its
 * ({@link Starcatcher#reroll}). On lava (a lava-proof hook) the lava's own catch instead ({@link LavaRoll}). The
 * table's treasure and Aquaculture's neptunium ask whether a fishing hook fishes open water, so the roll is given a stand-in hook
 * that is never in the world and answers for our float. Weights follow {@link FishTraits}, leaned by the rod and the angler's level.
 */
public final class CatchRoll {
    /** A fish's body when its kind has no entity to measure: a cod's. */
    private static final EntityDimensions DEFAULT_BODY = EntityDimensions.scalable(0.5F, 0.3F);
    /** The fish a spoon catches (data: Aquaculture's and vanilla's hunters of small fish). */
    public static final TagKey<Item> PREDATORS = ItemTags.create(HandsOnFishing.id("predators"));
    /** Rolls a spoon's catch is rerolled at most before nothing comes this time. */
    static final int PREDATOR_TRIES = 16;
    /** Rolls of vanilla's table at most to get a fish where Tide's own junk and treasure stand for vanilla's. */
    private static final int FISH_TRIES = 8;
    /** The seconds one level of vanilla's Lure takes off the wait. */
    private static final float LURE_SECONDS = 5.0F;

    private CatchRoll() {
    }

    /** The catch for this cast now: never empty in water; empty with no angler. */
    public static List<ItemStack> roll(TackleEntity tackle) {
        return roll(tackle, new Pools(tackle, kind -> true, true));
    }

    /**
     * A second catch that comes up with the first (a double hook): as {@link #roll(TackleEntity)}, but for what another mod gives
     * once and before any fish (Starcatcher's trophies and bottles): the first catch may be that one, not yet counted.
     */
    static List<ItemStack> rollSecond(TackleEntity tackle) {
        return roll(tackle, new Pools(tackle, kind -> true, false));
    }

    /** Rolls for one bite: each call a new roll, Tide's and Starcatcher's fish read once for all of them. */
    public static Supplier<List<ItemStack>> roller(TackleEntity tackle) {
        Pools pools = new Pools(tackle, kind -> true, true);
        return () -> roll(tackle, pools);
    }

    /**
     * As {@link #roll(TackleEntity)}, with Tide's and Starcatcher's fish (when they roll a fish of vanilla's again) from
     * {@code pools}: vanilla's fish stays when they have none such for the spot.
     */
    private static List<ItemStack> roll(TackleEntity tackle, Pools pools) {
        Player angler = tackle.angler();
        if (angler == null || !(tackle.level() instanceof ServerLevel server)) {
            return List.of();
        }
        // With Starcatcher: what it gives before any fish (a trophy the angler earned, a secret of the place, a message in a bottle).
        ItemStack special = pools.first.get();
        if (!special.isEmpty()) {
            return new ArrayList<>(List.of(special));
        }
        // With Tide: a crate of the place, or the loot of one of its special places, by its own odds.
        TideExtras extras = pools.tideFirst.get();
        if (!extras.items().isEmpty()) {
            return new ArrayList<>(extras.items());
        }
        if (tackle.aloft()) {
            // Hung in the air: only what lives in the air comes (Starcatcher's fish of the sky and the void, Tide's of the void),
            // each mod that has fish there an equal share.
            List<CatchPool> airs = new ArrayList<>();
            for (Supplier<CatchPool> pool : List.of(pools.starcatcher, pools.tideVoid)) {
                if (!pool.get().isEmpty()) {
                    airs.add(pool.get());
                }
            }
            ItemStack fish = airs.isEmpty() ? ItemStack.EMPTY
                    : airs.get(tackle.randomSource().nextInt(airs.size())).pick(tackle.randomSource());
            return fish.isEmpty() ? List.of() : new ArrayList<>(List.of(fish));
        }
        // The hook's own luck (the gold hooks, Aquaculture's nether star hook) is among the tackle's stats: counted once.
        float luck = luck(tackle) + CrabbersDelight.spotLuck(tackle);
        LootParams params = params(tackle, server, angler);
        if (WaterSurface.onLava(server, tackle.blockPosition())) {
            return LavaRoll.roll(tackle, server, params, luck, pools.tideLava, pools.starcatcher);
        }
        // With Crabber's Delight: a bait in the angler's tackle box picks the catch from its own table, as on any rod (a spoon has
        // no bait).
        List<ItemStack> boxed = tackle.spoon() ? null : CrabbersDelight.baitRoll(tackle, server, angler);
        if (boxed != null && !boxed.isEmpty()) {
            return boxed;
        }
        LootTable table = server.getServer().reloadableRegistries().getLootTable(BuiltInLootTables.FISHING);
        List<ItemStack> loot = new ArrayList<>(table.getRandomItems(params));
        // Where Tide has junk and treasure of its own (rolled above, and they did not come), vanilla's are not added to them.
        for (int i = 0; extras.fishOnly() && i < FISH_TRIES && !loot.isEmpty() && !FishTraits.isFish(loot.get(0)); i++) {
            loot = new ArrayList<>(table.getRandomItems(params));
        }
        if (loot.isEmpty()) {
            // As Aquaculture does when a biome's table gives nothing: its bones in the End, a cod in water.
            ItemStack bones = Aquaculture.fishBones(1);
            if (server.dimension() == Level.END && !bones.isEmpty()) {
                loot.add(bones);
            } else if (server.getFluidState(tackle.blockPosition()).is(FluidTags.WATER)) {
                loot.add(new ItemStack(Items.COD));
                HandsOnFishing.LOGGER.warn("The fishing loot was empty at {} in {}", tackle.blockPosition(),
                        server.getBiome(tackle.blockPosition()).unwrapKey().map(key -> key.location().toString()).orElse("?"));
            }
        }
        // With Tide or Starcatcher: a fish of vanilla's becomes one of theirs that lives here (for Starcatcher the bait on the hook
        // is its bait; a spoon has none). With both, each is first as often as the other; the second gets what vanilla's still is.
        if (Tide.loaded() && Starcatcher.loaded() && tackle.randomSource().nextBoolean()) {
            loot = Starcatcher.reroll(loot, pools.starcatcher, tackle.randomSource());
            return Tide.reroll(loot, pools.tide, tackle.randomSource());
        }
        loot = Tide.reroll(loot, pools.tide, tackle.randomSource());
        return Starcatcher.reroll(loot, pools.starcatcher, tackle.randomSource());
    }

    /**
     * What a fishing loot table is rolled with at the tackle: the rod, the angler, a stand-in hook, the luck of all three and of the
     * place (Crabber's Delight's fishing spots).
     */
    private static LootParams params(TackleEntity tackle, ServerLevel server, Player angler) {
        ItemStack rod = tackle.rod();
        return new LootParams.Builder(server)
                .withParameter(LootContextParams.ORIGIN, tackle.position())
                .withParameter(LootContextParams.TOOL, rod)
                .withParameter(LootContextParams.THIS_ENTITY, probe(tackle))
                .withParameter(LootContextParams.ATTACKING_ENTITY, angler)
                .withLuck(luck(tackle) + CrabbersDelight.spotLuck(tackle))
                .create(LootContextParamSets.FISHING);
    }

    /**
     * Tide's and Starcatcher's fish for one bite at the tackle, of the kinds {@code takes}: each read the first time a roll asks
     * (only a fish of vanilla's is rolled again), then kept for the bite's other rolls.
     */
    private static final class Pools {
        final Supplier<CatchPool> tide;
        /** Tide's lava fish, for a float on lava. */
        final Supplier<CatchPool> tideLava;
        /** Tide's void fish, for a float hung in the air. */
        final Supplier<CatchPool> tideVoid;
        /** What Tide gives besides fish this bite (a crate, a special place's loot); nothing when {@code extras} is false. */
        final Supplier<TideExtras> tideFirst;
        final Supplier<CatchPool> starcatcher;
        /** What Starcatcher gives before any fish this bite; nothing for the rolls that ask fish alone ({@code extras} false). */
        final Supplier<ItemStack> first;

        Pools(TackleEntity tackle, Predicate<Item> takes, boolean extras) {
            first = Suppliers.memoize(() -> {
                Player angler = tackle.angler();
                ItemStack rod = tackle.rod();
                ItemStack bait = RodData.hasLure(rod) ? ItemStack.EMPTY : RodTackle.bait(rod);
                return !extras || angler == null ? ItemStack.EMPTY : Starcatcher.first(tackle, angler, rod, bait);
            });
            Supplier<Boolean> open = Suppliers.memoize(() -> openWater(tackle.level(), tackle.blockPosition()));
            tide = Suppliers.memoize(() -> {
                Player angler = tackle.angler();
                ItemStack rod = tackle.rod();
                float luck = luck(tackle);
                return tackle.level() instanceof ServerLevel server
                        ? Tide.pool(server, tackle.position(), rod, Mth.floor(luck), takes, tackle.randomSource(), open::get)
                        : CatchPool.NONE;
            });
            tideVoid = Suppliers.memoize(() -> {
                Player angler = tackle.angler();
                ItemStack rod = tackle.rod();
                float luck = luck(tackle);
                return tackle.level() instanceof ServerLevel server && overVoid(server, tackle)
                        ? Tide.voidPool(server, tackle.position(), rod, Mth.floor(luck), takes, tackle.randomSource()) : CatchPool.NONE;
            });
            tideFirst = Suppliers.memoize(() -> {
                Player angler = tackle.angler();
                if (!extras || angler == null || !(tackle.level() instanceof ServerLevel server)
                        || tackle.aloft() && !overVoid(server, tackle)) {
                    return TideExtras.NONE;
                }
                ItemStack rod = tackle.rod();
                ItemStack bait = RodData.hasLure(rod) ? ItemStack.EMPTY : RodTackle.bait(rod);
                float luck = luck(tackle);
                Tide.Medium medium = tackle.aloft() ? Tide.Medium.AIR
                        : WaterSurface.onLava(server, tackle.blockPosition()) ? Tide.Medium.LAVA : Tide.Medium.WATER;
                return Tide.first(server, tackle.position(), rod, bait, Mth.floor(luck), medium, open::get, tackle.randomSource(),
                        table -> server.getServer().reloadableRegistries().getLootTable(table).getRandomItems(params(tackle, server, angler)));
            });
            tideLava = Suppliers.memoize(() -> {
                Player angler = tackle.angler();
                ItemStack rod = tackle.rod();
                float luck = luck(tackle);
                return tackle.level() instanceof ServerLevel server
                        ? Tide.lavaPool(server, tackle.position(), rod, Mth.floor(luck), takes, tackle.randomSource()) : CatchPool.NONE;
            });
            starcatcher = Suppliers.memoize(() -> {
                Player angler = tackle.angler();
                ItemStack rod = tackle.rod();
                ItemStack bait = RodData.hasLure(rod) ? ItemStack.EMPTY : RodTackle.bait(rod);
                return angler == null ? CatchPool.NONE : Starcatcher.pool(tackle, angler, rod, bait, takes);
            });
        }
    }

    /** Whether nothing is under the tackle down to the void: a cloud float over a meadow hangs in the sky, not over it. */
    private static boolean overVoid(ServerLevel server, TackleEntity tackle) {
        BlockPos at = tackle.blockPosition();
        return at.getY() < server.getMinBuildHeight()
                || server.getHeight(Heightmap.Types.MOTION_BLOCKING, at.getX(), at.getZ()) <= server.getMinBuildHeight();
    }

    /** A stand-in fishing hook at the tackle, for what asks for a hook (the table's open water, the fishing advancements). */
    static FishingHook probe(TackleEntity tackle) {
        return new Probe(tackle.level(), tackle.position(), openWater(tackle.level(), tackle.blockPosition()), null);
    }

    /** As {@link #probe}, and it says whose it is: for a mod told of a catch, which reads the angler off the hook. */
    static FishingHook probe(TackleEntity tackle, Player angler) {
        return new Probe(tackle.level(), tackle.position(), openWater(tackle.level(), tackle.blockPosition()), angler);
    }

    /**
     * Levels of Luck of the Sea, as vanilla counts them at a cast: the rod's enchantments (a data pack's too) and what other mods add
     * there for the angler (Artifacts' hat). The hook's luck comes with the tackle's stats ({@code TackleTable}).
     */
    public static int luck(ItemStack rod, @Nullable Player angler) {
        return angler != null && angler.level() instanceof ServerLevel server ? EnchantmentHelper.getFishingLuckBonus(server, rod, angler)
                : level(rod, Enchantments.LUCK_OF_THE_SEA);
    }

    /** All the luck a table is rolled with at the tackle: the rod's, the angler's own (the luck attribute) and the tackle's. */
    static float luck(TackleEntity tackle) {
        Player angler = tackle.angler();
        return luck(tackle.rod(), angler) + (angler == null ? 0.0F : angler.getLuck()) + tackle.stats().luck();
    }

    /** An enchantment's level on the rod, read without the registries (1.21.1: enchantments are data): where there is no angler to ask for. */
    private static int level(ItemStack rod, ResourceKey<Enchantment> enchantment) {
        for (var entry : rod.getTagEnchantments().entrySet()) {
            if (entry.getKey().is(enchantment)) {
                return entry.getIntValue();
            }
        }
        return 0;
    }

    /**
     * What a spoon takes: the catch rolled again until it is a fish of the tag {@code handson_fishing:predators} that
     * comes to this angler's level; empty when the water has none to give after {@link #PREDATOR_TRIES} rolls (nothing comes this
     * time). Never junk or treasure.
     */
    public static List<ItemStack> rollPredator(TackleEntity tackle) {
        Player angler = tackle.angler();
        Predicate<Item> hunts = kind -> new ItemStack(kind).is(PREDATORS) && comes(kind, angler);
        // Tide's and Starcatcher's predators for this spot are read once for all the tries.
        Pools pools = new Pools(tackle, hunts, false);
        for (int i = 0; i < PREDATOR_TRIES; i++) {
            List<ItemStack> loot = roll(tackle, pools);
            if (loot.isEmpty()) {
                return loot;
            }
            ItemStack first = loot.get(0);
            if (first.is(PREDATORS) && comes(first.getItem(), angler)) {
                return loot;
            }
        }
        return List.of();
    }

    /**
     * How much quicker a fish comes: Lure, as vanilla counts it at a cast (the rod's enchantments, a data pack's too, and what other
     * mods add for the angler, as Artifacts' hat), and the bait's own speed, as Aquaculture counts them (at most 5); a spoon takes no
     * bait.
     */
    public static int lureSpeed(ItemStack rod, @Nullable Player angler) {
        int lure = angler != null && angler.level() instanceof ServerLevel server
                ? Math.round(EnchantmentHelper.getFishingTimeReduction(server, rod, angler) / LURE_SECONDS) : level(rod, Enchantments.LURE);
        if (RodData.hasLure(rod)) {
            return Math.min(5, lure);
        }
        lure += Tackle.baitLure(RodTackle.bait(rod));
        return Math.min(5, lure);
    }

    /** The hook on the rod, or none; none too while a spoon takes the line's end (the hook waits unused). */
    public static HookKind hook(ItemStack rod) {
        if (RodData.hasLure(rod)) {
            return HookKind.NONE;
        }
        return RodTackle.hook(rod);
    }

    /** Vanilla's open water: the 5 x 4 x 5 blocks around the hook are open water under at most open air, nothing else. */
    static boolean openWater(Level level, BlockPos pos) {
        Area seen = Area.INVALID;
        for (int dy = -1; dy <= 2; dy++) {
            Area layer = layer(level, pos.offset(-2, dy, -2), pos.offset(2, dy, 2));
            if (layer == Area.INVALID || layer == Area.ABOVE_WATER && seen == Area.INVALID
                    || layer == Area.INSIDE_WATER && seen == Area.ABOVE_WATER) {
                return false;
            }
            seen = layer;
        }
        return true;
    }

    private enum Area {
        ABOVE_WATER, INSIDE_WATER, INVALID
    }

    private static Area layer(Level level, BlockPos from, BlockPos to) {
        Area area = null;
        for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
            Area one = block(level, pos);
            if (area == null) {
                area = one;
            } else if (area != one) {
                return Area.INVALID;
            }
        }
        return area == null ? Area.INVALID : area;
    }

    private static Area block(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.isAir() || state.is(Blocks.LILY_PAD)) {
            return Area.ABOVE_WATER;
        }
        FluidState fluid = state.getFluidState();
        return fluid.is(FluidTags.WATER) && fluid.isSource() && state.getCollisionShape(level, pos).isEmpty() ? Area.INSIDE_WATER : Area.INVALID;
    }

    // ---- Weights ----

    /**
     * A fish's weight in pounds between its kind's lightest and heaviest ({@link FishTraits}), leaned
     * toward the heavy end by the rod's trophy points and by good water ({@code spot}, {@link Spot}: by the bank and in the shallows
     * only the smaller part of the range comes); 0 for what is no fish. {@code waterDepth}: NaN when not known.
     */
    public static double weigh(Item kind, TackleStats stats, @Nullable Player angler, double waterDepth, double spot, RandomSource random) {
        double max = maxWeight(kind);
        if (max <= 0.0D) {
            return 0.0D;
        }
        double min = Catches.minWeight(kind);
        int level = anglerLevel(angler);
        // The heaviest that comes to this angler: as far up the kind's range as their level allows; at the start never over the
        // kind's usual size, so the first fish look ordinary.
        double top = min + AnglerProgress.sizeShare(level) * (max - min);
        if (level <= AnglerProgress.START_LEVELS) {
            top = Math.min(top, Catches.weightAt(kind, 1.0D));
        }
        // The lightest that comes: a master never meets the small ones of a kind.
        double bottom = min + AnglerProgress.sizeFloor(level) * (max - min);
        top = bottom + Spot.top(spot) * Math.max(0.0D, top - bottom);
        double lean = 1.0D + 0.6D * stats.get(Stat.TROPHY) + AnglerProgress.levelLean(level) + Spot.lean(spot);
        double roll = 1.0D - Math.pow(1.0D - random.nextDouble(), lean);
        // With Starcatcher's hat of bigger fish: weighed again that many times, the heaviest kept.
        for (int more = Starcatcher.effects(angler, ItemStack.EMPTY).weighings(); more > 0; more--) {
            roll = Math.max(roll, 1.0D - Math.pow(1.0D - random.nextDouble(), lean));
        }
        int trophy = stats.get(Stat.TROPHY);
        // A giant now and then from the giants' level; after a long run without one, the next the rod holds is one.
        boolean pity = angler != null && level >= AnglerProgress.GIANT_LEVEL && AnglerProgress.of(angler).sinceGiant() >= AnglerProgress.GIANT_PITY;
        if (pity || random.nextDouble() < AnglerProgress.giantChance(level, trophy)) {
            double giant = giant(kind, max, trophy, angler, waterDepth, random);
            if (!pity || stats.tooStrong(power(kind, giant)) <= 0.0F) {
                return giant;
            }
        }
        return bottom + roll * (top - bottom);
    }

    /**
     * A giant's weight: past anything its kind grows to, as long as the angler's experience lets it be (up to twelve blocks)
     * and the water holds it: never taller than the water under the float, over 3 blocks long only in 5 blocks of water, over 6
     * only in ocean depth. Most giants are a little over the largest; the rod's trophy points lean toward the monsters. The
     * weight is the one its size is drawn at ({@link Catches#weightAt}).
     */
    private static double giant(Item kind, double max, int trophy, @Nullable Player angler, double waterDepth, RandomSource random) {
        double smallest = Catches.scale(kind, 1.25D * max);
        double body = bodyLength(kind);
        int xp = angler == null ? AnglerProgress.GIANT_XP_FULL : AnglerProgress.of(angler).xp();
        double length = AnglerProgress.giantLength(xp);
        if (!Double.isNaN(waterDepth)) {
            length = Math.min(length, waterDepth < DEEP_WATER ? LONG_IN_SHALLOWS : waterDepth < OCEAN_DEPTH ? LONG_IN_DEEP : length);
        }
        double largest = length / body;
        if (!Double.isNaN(waterDepth)) {
            EntityDimensions dimensions = LiveFish.typeOf(kind).map(EntityType::getDimensions).orElse(DEFAULT_BODY);
            largest = Math.min(largest, (waterDepth + 0.3D) / Math.max(0.1D, dimensions.height()));
        }
        largest = Mth.clamp(largest, smallest, Catches.GIANT_SCALE_MAX);
        double lean = Math.max(1.0D, 2.5D - 0.25D * trophy);
        double scale = smallest + (largest - smallest) * Math.pow(random.nextDouble(), lean);
        return Catches.weightAt(kind, scale);
    }

    /** A fish's length at its kind's usual size, mouth to tail (its body's width and a little). */
    private static double bodyLength(Item kind) {
        return LiveFish.typeOf(kind).map(EntityType::getDimensions).orElse(DEFAULT_BODY).width() + 0.1D;
    }

    /** How long a fish of this weight is, blocks. */
    public static double length(Item kind, double weight) {
        return Catches.scale(kind, weight) * bodyLength(kind);
    }

    /**
     * A fish's power by its weight and size: a monster ({@link AnglerProgress#GIANT_MONSTER_LENGTH} blocks long and more) is a
     * class of its own, 6, which only the strongest rods hold.
     */
    public static int power(Item kind, double weight) {
        return length(kind, weight) >= AnglerProgress.GIANT_MONSTER_LENGTH ? MONSTER : power(weight);
    }

    /** The heaviest a fish of this kind can be; 0 for what is no fish. */
    public static double maxWeight(Item kind) {
        return Catches.maxWeight(kind);
    }

    /** The power of a monster: a giant six blocks long and more. */
    public static final int MONSTER = 6;
    /** Water under the float (blocks) a giant over {@link #LONG_IN_SHALLOWS} blocks needs, and one over {@link #LONG_IN_DEEP}. */
    private static final double DEEP_WATER = 5.0D;
    private static final double OCEAN_DEPTH = 8.0D;
    private static final double LONG_IN_SHALLOWS = 3.0D;
    private static final double LONG_IN_DEEP = 6.0D;

    /**
     * Of the fish too strong for the tackle, the share that still come to the bait, circle it and turn away, so the angler sees
     * the rod is too weak; the rest come as one the rod holds. More, and fish swimming up to the hook and leaving would be most
     * of a weak rod's bites.
     */
    public static final float SHOWN_REFUSAL = 0.2F;

    /** The fish that comes for the bait: its weight (below 0: nothing comes), and whether it turns away from the tackle. */
    public record Fit(double weight, boolean refuses) {
    }

    /**
     * How a fish of {@code weight} meets the tackle. One the rod holds comes as rolled. One too strong for it (by
     * {@link TackleStats#tooStrong}) mostly comes as a smaller one of its kind in the upper half of what the rod holds, a good
     * fish for that rod; one in five ({@link #SHOWN_REFUSAL}) comes as it is and turns away. A kind too strong even at its
     * smallest comes in no other way: nothing comes then.
     */
    public static Fit fit(Item kind, double weight, TackleStats stats, RandomSource random) {
        if (random.nextFloat() >= stats.tooStrong(power(kind, weight))) {
            return new Fit(weight, false);
        }
        if (random.nextFloat() < SHOWN_REFUSAL) {
            return new Fit(weight, true);
        }
        double limit = Math.min(classTop(stats.holdsUpTo()), maxWeight(kind)) * 0.98D;
        double min = Catches.minWeight(kind);
        if (limit <= min) {
            return new Fit(-1.0D, false);
        }
        double from = Math.max(min, limit * 0.5D);
        return new Fit(from + random.nextDouble() * (limit - from), false);
    }

    /** The heaviest a fish of weight class {@code power} is (a class 5 fish has no top: any weight). */
    public static double classTop(int power) {
        return switch (power) {
            case 1 -> 1.5D;
            case 2 -> 6.0D;
            case 3 -> 25.0D;
            case 4 -> 100.0D;
            default -> power <= 0 ? 0.0D : Double.MAX_VALUE;
        };
    }

    /** A fish's power, 1 (a minnow) to 5 (a tuna), from its weight in pounds; 0 for what is no fish. */
    public static int power(double weight) {
        if (weight <= 0.0D) {
            return 0;
        }
        return weight < 1.5D ? 1 : weight < 6.0D ? 2 : weight < 25.0D ? 3 : weight < 100.0D ? 4 : 5;
    }

    /** Whether a fish of this kind comes to this angler at all: its smallest is within their level's weight class. */
    public static boolean comes(Item kind, @Nullable Player angler) {
        return AnglerProgress.comes(Catches.minWeight(kind), anglerLevel(angler));
    }

    /** Whether a fish of this kind is too small to come to this angler, as long as something else can. */
    public static boolean tooSmall(Item kind, @Nullable Player angler) {
        return AnglerProgress.tooSmall(Catches.maxWeight(kind), anglerLevel(angler));
    }

    /** The angler's level; the top one without an angler. */
    private static int anglerLevel(@Nullable Player angler) {
        return angler == null ? AnglerProgress.MAX_LEVEL : AnglerProgress.of(angler).level();
    }

    /**
     * The stand-in hook a fishing table is rolled with: placed at our float, never added to the world, never made an angler's own
     * (so no player's {@code fishing} is touched). It only answers whether it lies in open water, and whose it is when it was told.
     */
    private static final class Probe extends FishingHook {
        private final boolean open;
        @Nullable
        private final Player angler;

        Probe(Level level, Vec3 at, boolean open, @Nullable Player angler) {
            super(EntityType.FISHING_BOBBER, level);
            this.open = open;
            this.angler = angler;
            setPos(at.x, at.y, at.z);
        }

        @Override
        public boolean isOpenWaterFishing() {
            return open;
        }

        @Override
        @Nullable
        public Player getPlayerOwner() {
            return angler;
        }
    }
}
