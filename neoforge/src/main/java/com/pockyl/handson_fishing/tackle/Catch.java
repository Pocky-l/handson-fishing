package com.pockyl.handson_fishing.tackle;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.angler.Catches;
import com.pockyl.handson_fishing.angler.FishTraits;
import com.pockyl.handson_fishing.angler.Hints;
import com.pockyl.handson_fishing.compat.Aquaculture;
import com.pockyl.handson_fishing.compat.CatchEffects;
import com.pockyl.handson_fishing.compat.CrabbersDelight;
import com.pockyl.handson_fishing.compat.HybridAquatic;
import com.pockyl.handson_fishing.compat.Starcatcher;
import com.pockyl.handson_fishing.life.FishMind;
import com.pockyl.handson_fishing.rod.HookKind;
import com.pockyl.handson_fishing.rod.TackleStats;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * What is coming to the bait or on the line of one cast, the server's: the wait for it, the fish that comes (or the junk the hook
 * snags), what was rolled, and once struck the catch, its weight and its fight. The states read and change it; the tackle shows
 * what a client needs of it through its synced data.
 */
public final class Catch {
    /** How much longer the wait is with no bait on the hook. */
    public static final int UNBAITED_WAIT = 3;
    /**
     * The share of bites (and of spoon strikes) a fish already near the hook takes, whatever kind the catch rolled: the angler
     * catches the fish they see about the float. The rest, and every bite with no such fish near, are of the rolled kind.
     */
    public static final float NEAR_FIRST = 0.8F;
    /** How many times the catch is rolled again for a fish that fits the angler's level. */
    private static final int REROLLS = 8;
    /** Nibbles before the take, at most (at least one). */
    public static final int MAX_NIBBLES = 2;
    /** Ticks a take lasts at the least before the fish lets go, whatever the hook's window. */
    public static final int TAKE_MIN = 60;
    /** Ticks the catch takes from the water to the angler: a reel's, a pole's. */
    public static final int REEL_LIFT = 10;
    public static final int POLE_LIFT = 8;
    /**
     * Ticks the landed catch hangs on the line in front of the angler, to be looked at, then the ticks the angler takes it off the
     * hook and puts it away (the off hand reaches for it, first person); it goes into the inventory at the end.
     */
    public static final int HANG = 15;
    public static final int UNHOOK = 24;
    /** Ticks from the swing's end to the catch in the inventory. */
    public static final int SHOW = HANG + UNHOOK;
    /** Ticks more a trophy hangs before the hand takes it: a moment longer to admire it. */
    public static final int TROPHY_HANG = 20;
    /** Aquaculture's sizes: a fish at this share of its kind's largest weight or more is large or massive, a trophy. */
    public static final double TROPHY_SHARE = 0.8D;

    private final TackleEntity tackle;
    /** How much quicker something comes: Lure and the bait's speed, read at the cast. */
    final int lureSpeed;
    /** Ticks of the wait left before something comes; below 0 before the wait is drawn. */
    int lureTicks = -1;
    /** In a pool with no room to swim: the time a fish would have swum has been waited for the next bite. */
    private boolean crampedWait;
    /** The tackle's tick of the last twitch that cut the wait. */
    int twitchedAt = -1000;
    /** Whether a fish that came may turn away (the tests' fish never do). */
    boolean wary = true;
    /** The tests: a predator comes for a spoon on the first tick it moves. */
    boolean eager;
    /** Ticks the float has been out of the water while something was at the bait. */
    int outOfWater;
    /** The live fish coming to, at or on the hook; null when none is (junk, a fish bitten unseen). */
    @Nullable
    LiveFish fish;
    /** What comes for the bait, rolled when it came: the fish's catch, or the junk the hook snags. */
    @Nullable
    List<ItemStack> coming;
    /** The weight of the fish coming (its power decides whether it takes), and its kind; below 0 for none. */
    double comingWeight = -1.0D;
    @Nullable
    Item comingKind;
    /** The fish coming is too strong for the tackle and turns away from the bait, decided when it came. */
    boolean refuses;
    /**
     * What bites does not show itself (a hat of Starcatcher's that hides the catch): it bites unseen and is an unknown fish on the
     * line until it is lifted out.
     */
    boolean hidden;
    /** Where what bites came from: lava under the float, or the air it hangs in (neither: water). */
    boolean fromLava;
    boolean fromAir;
    /** What is on the hook, as it will be landed. */
    @Nullable
    List<ItemStack> hooked;
    @Nullable
    FishFight fight;
    double weight;
    double share;
    boolean weighed;
    /** Ticks this cast has waited for a bite, for the hints on a slow one. */
    int waited;
    /** The tackle's age when the hook was set: the fight's start. */
    int hookedAt;
    /** Where the float lay when the hook was set: what floats there (Lili's Lucky Lures' fish pools) gives its loot at the landing. */
    Vec3 hookedFrom = Vec3.ZERO;
    /** The fish hooked was one an angler let go before: landed, it pays no experience. */
    boolean again;
    /** The rod the fish was hooked on: the catch is landed with it even when the angler holds something else by then. */
    ItemStack landedWith = ItemStack.EMPTY;

    Catch(TackleEntity tackle, ItemStack rod) {
        this.tackle = tackle;
        lureSpeed = CatchRoll.lureSpeed(rod, tackle.angler());
    }

    /** Ticks the catch's swing out of the water takes, before it hangs to be looked at. */
    public static int liftTicks(boolean pole) {
        return pole ? POLE_LIFT : REEL_LIFT;
    }

    /** Ticks until something comes: half vanilla's 5 to 30 seconds less 2.5 a lure level (the bait's speed counted in), x3 bare. */
    public static int lureWait(int lureSpeed, boolean baited, RandomSource random) {
        int ticks = Math.max(20, Mth.nextInt(random, 50, 300) - lureSpeed * 50);
        return baited ? ticks : ticks * UNBAITED_WAIT;
    }

    /** A fresh wait for this cast, by the rod's bite rate; short in a fishing spot of Crabber's Delight. */
    public int fullWait() {
        return Math.min(CrabbersDelight.waitCap(tackle),
                Math.round(lureWait(lureSpeed, tackle.baited(), tackle.randomSource()) * tackle.stats().bite() * worn() * byHour()));
    }

    /** Half a fresh wait: after a fish turned away or left the bait. */
    int halfWait() {
        return Math.min(CrabbersDelight.waitCap(tackle),
                Math.round(lureWait(lureSpeed, tackle.baited(), tackle.randomSource()) * tackle.stats().bite() * worn() * byHour() / 2.0F));
    }

    /** How many times as long the wait is in this hour: shorter with Hybrid Aquatic's barbed hook by day, its glowing one at night. */
    private float byHour() {
        return HybridAquatic.waitScale(tackle.stats().features(), tackle.level());
    }

    /** How many times longer the wait is for what the angler wears and has drunk (Starcatcher's hats and potions). */
    private float worn() {
        return Starcatcher.effects(tackle.angler(), ItemStack.EMPTY).waitScale();
    }

    /**
     * Something comes for the bait, as the catch is rolled (its biome, hook and luck): a fish swims to it (one of the lake nearby,
     * else one of the rolled kind from out in the water, else, with no fish to show, it bites unseen), or the hook snags the junk
     * or treasure. {@code forced}: the catch to use instead of a roll (the tests).
     */
    public void somethingComes(@Nullable List<ItemStack> forced) {
        somethingComes(forced, forced == null && tackle.randomSource().nextFloat() < NEAR_FIRST);
    }

    /** As {@link #somethingComes(List)}, a fish already near the hook taking the bite whatever the kind when {@code near}. */
    public void somethingComes(@Nullable List<ItemStack> forced, boolean near) {
        if (!(tackle.level() instanceof ServerLevel server)) {
            return;
        }
        Player holder = tackle.angler();
        Supplier<List<ItemStack>> roller = CatchRoll.roller(tackle);
        List<ItemStack> rolled = forced != null ? forced : roller.get();
        lureTicks = -1;
        if (rolled.isEmpty()) {
            if (tackle.aloft() && holder != null) {
                // Nothing lives in this air: the angler is told, and the wait goes on.
                holder.displayClientMessage(Component.translatable("message." + HandsOnFishing.MOD_ID + ".air_empty"), true);
            }
            return;
        }
        ItemStack first = rolled.get(0);
        comingWeight = -1.0D;
        comingKind = null;
        refuses = false;
        hidden = false;
        fromAir = tackle.aloft();
        fromLava = !fromAir && WaterSurface.onLava(server, tackle.blockPosition());
        // The angler's level picks which fish come, never whether a fish, junk or treasure comes: a kind too big for the level
        // never comes, and a small kind does not bother a master, so the fish is rolled again among fish alone (junk and
        // treasure rolled meanwhile are passed over), keeping the water's share of junk and treasure as Aquaculture has it.
        // A small kind still comes when no other does; with only too big kinds, nothing comes this time.
        if (FishTraits.isFish(first) && !fits(first.getItem(), holder)) {
            rolled = forLevel(rolled, forced == null ? roller : List::of, kind -> CatchRoll.comes(kind, holder),
                    kind -> fits(kind, holder));
            if (rolled == null) {
                lureTicks = halfWait();
                return;
            }
            first = rolled.get(0);
        }
        coming = rolled;
        if (!FishTraits.isFish(first)) {
            tackle.to(TackleState.SNAG);
            return;
        }
        // Most bites are the fish already swimming near the hook, of whatever kind: the angler sees what is there and catches
        // it. Kinds the angler's level keeps away, and small ones a master is past, are left out. A rolled kind that never swims
        // to the hook (another mod's creature, a kind with no fish to show) keeps its bite: the fish around would take them all.
        Vec3 hook = tackle.hookPoint();
        LiveFish found = null;
        // Lava hides what bites, and so does the air a cloud float hangs in: no fish swims in there, every bite is unseen until
        // the fish is lifted out. With Starcatcher, a hat that hides the catch does the same in water.
        float hides = tackle.aloft() ? 0.0F : Starcatcher.effects(holder, ItemStack.EMPTY).hidden();
        hidden = hides > 0.0F && tackle.randomSource().nextFloat() < hides;
        boolean lava = WaterSurface.onLava(server, tackle.blockPosition()) || tackle.aloft() || hidden;
        if (near && !lava && LiveFish.swims(server, first.getItem())) {
            found = LiveFish.seekAny(server, hook, item -> FishTraits.isFish(new ItemStack(item)) && fits(item, holder));
            if (found != null) {
                rolled = withFirst(rolled, found.item());
                coming = rolled;
                first = rolled.get(0);
            }
        }
        // Else the roll decides the kind (and so how big it may be); a fish of that kind from the lake comes if one is near, else
        // one swims in from out in the water.
        if (found == null && !lava) {
            found = LiveFish.seek(server, hook, first.getItem());
        }
        if (found == null && holder != null && !lava) {
            found = LiveFish.arrive(server, hook, holder.position(), first.getItem(), tackle.randomSource());
        }
        if (found == null && !lava && forced == null && !crampedWait && LiveFish.swims(server, first.getItem())
                && LiveFish.cramped(server, hook)) {
            // A pool too small for a fish to swim in: the bite is unseen, but the time the swim and the look at the bait take in open
            // water passes all the same, or a hole dug for a rod would beat a lake.
            crampedWait = true;
            tackle.tell(Hints.TINY_WATER);
            coming = null;
            lureTicks = halfWait();
            return;
        }
        crampedWait = false;
        comingKind = first.getItem();
        double rolledWeight = CatchRoll.weigh(comingKind, tackle.stats(), holder, tackle.waterDepth, Spot.of(tackle), tackle.randomSource());
        comingWeight = fitted(comingKind, rolledWeight);
        if (comingWeight < 0.0D) {
            // A kind too strong for the tackle even at its smallest, and not the one in five shown: nothing comes this time.
            if (found != null) {
                found.release(hook, 0.05D, holder, 1.0F);
            }
            coming = null;
            comingKind = null;
            lureTicks = halfWait();
            return;
        }
        tackle.getEntityData().set(TackleEntity.DATA_WEIGHT, (float) comingWeight);
        tackle.getEntityData().set(TackleEntity.DATA_FISH_SCALE, Catches.scale(comingKind, comingWeight));
        if (found == null) {
            if (refuses) {
                // Bitten unseen by a fish too strong for the tackle: it leaves the bait, and the wait goes on.
                tellTooStrong();
                refuses = false;
                coming = null;
                lureTicks = halfWait();
                return;
            }
            tackle.to(TackleState.NIBBLE);
            return;
        }
        fish = found;
        tackle.getEntityData().set(TackleEntity.DATA_FISH, found.id());
        tackle.to(TackleState.APPROACH);
    }

    /**
     * A predator comes for the moving spoon: Aquaculture's catch rolled until it is a predator ({@link CatchRoll#rollPredator}); a
     * free one of that kind near the spoon darts in, else one comes up from behind and under it. Nothing comes when the water gives
     * no predator or has no room for one: the retrieve goes on. {@code forced}: the catch to use instead of a roll (the tests).
     */
    public void spoonBite(@Nullable List<ItemStack> forced) {
        Player holder = tackle.angler();
        if (!(tackle.level() instanceof ServerLevel server) || holder == null) {
            return;
        }
        List<ItemStack> rolled = forced != null ? forced : CatchRoll.rollPredator(tackle);
        if (rolled.isEmpty()) {
            return;
        }
        Item kind = rolled.get(0).getItem();
        Vec3 spoon = tackle.position();
        LiveFish found = null;
        if (forced == null && tackle.randomSource().nextFloat() < NEAR_FIRST) {
            // A predator already near the spoon, of whatever kind, darts at it first.
            found = LiveFish.seekAny(server, spoon, LiveFish.DASH_NOTICE,
                    item -> LiveFish.typeOf(item).map(type -> type.is(FishMind.PREDATORS)).orElse(false) && CatchRoll.comes(item, holder));
            if (found != null) {
                rolled = withFirst(rolled, found.item());
                kind = rolled.get(0).getItem();
            }
        }
        if (found == null) {
            found = LiveFish.seek(server, spoon, kind, LiveFish.DASH_NOTICE);
        }
        if (found == null) {
            found = LiveFish.below(server, spoon, holder.position(), kind, tackle.randomSource());
        }
        if (found == null) {
            return;
        }
        coming = rolled;
        comingKind = kind;
        comingWeight = CatchRoll.weigh(kind, tackle.stats(), holder, tackle.waterDepth, Spot.of(tackle), tackle.randomSource());
        tackle.getEntityData().set(TackleEntity.DATA_WEIGHT, (float) comingWeight);
        tackle.getEntityData().set(TackleEntity.DATA_FISH_SCALE, Catches.scale(kind, comingWeight));
        fish = found;
        tackle.getEntityData().set(TackleEntity.DATA_FISH, found.id());
        tackle.to(TackleState.CHASE);
    }

    /**
     * The catch for the angler's level when the fish {@code rolled} does not fit it: rolled again ({@code roll}) among fish
     * alone, junk and treasure passed over, so the level never turns a fish into junk. A fish that {@code fits} first; else the
     * first one that at least {@code comes} (a small kind, the first roll's own included); null with none.
     */
    @Nullable
    public static List<ItemStack> forLevel(List<ItemStack> rolled, Supplier<List<ItemStack>> roll, Predicate<Item> comes,
                                           Predicate<Item> fits) {
        List<ItemStack> small = comes.test(rolled.get(0).getItem()) ? rolled : null;
        for (int tries = 0; tries < REROLLS; tries++) {
            List<ItemStack> again = roll.get();
            if (again.isEmpty() || !FishTraits.isFish(again.get(0)) || !comes.test(again.get(0).getItem())) {
                continue;
            }
            if (fits.test(again.get(0).getItem())) {
                return again;
            }
            if (small == null) {
                small = again;
            }
        }
        return small;
    }

    /** Whether a fish of {@code kind} comes to {@code angler} at their level and is not too small for them. */
    private static boolean fits(Item kind, @Nullable Player angler) {
        return CatchRoll.comes(kind, angler) && !CatchRoll.tooSmall(kind, angler);
    }

    /** {@code rolled} with its first item (the fish) swapped for {@code fish}, the rest of the catch kept. */
    private static List<ItemStack> withFirst(List<ItemStack> rolled, ItemStack fish) {
        List<ItemStack> mine = new ArrayList<>(rolled);
        mine.set(0, fish.copyWithCount(1));
        return mine;
    }

    void spoonBite() {
        spoonBite(null);
    }

    /** For the tests: a fish at the bait at once, nibbling. */
    public void arrive() {
        tackle.to(TackleState.NIBBLE);
    }

    /** For the tests: fish that come never turn away. */
    public void trusting() {
        wary = false;
    }

    /** For the tests: a predator comes for the spoon on the first tick it moves (never while it lies still). */
    public void eager() {
        eager = true;
    }

    /** Why a fish that came to the bait turns away from it; {@code NONE}: it tries it. */
    enum TurnAway {
        NONE,
        /** Shy of the tackle (its stealth): startled, it darts off. */
        SHY,
        /** Too strong for the tackle, as decided when it came: it tried the bait and swims off. */
        STRONG
    }

    /** Whether, and why, a fish that circled the bait turns away; the angler is told each reason the first time. */
    TurnAway turnAway() {
        if (tackle.randomSource().nextFloat() < tackle.stats().wary()) {
            tackle.tell(Hints.SHY);
            return TurnAway.SHY;
        }
        if (refuses) {
            tellTooStrong();
            return TurnAway.STRONG;
        }
        return TurnAway.NONE;
    }

    /** The weight of the fish that comes as the tackle meets it ({@link CatchRoll#fit}); the tests' fish are never refused. */
    private double fitted(Item kind, double weight) {
        if (!wary) {
            refuses = false;
            return weight;
        }
        CatchRoll.Fit fit = CatchRoll.fit(kind, weight, tackle.stats(), tackle.randomSource());
        refuses = fit.refuses();
        return fit.weight();
    }

    /** Tells the angler, the first time, that a fish was too strong for the rod (a monster has its own line). */
    private void tellTooStrong() {
        int power = comingWeight < 0.0D || comingKind == null ? 0 : CatchRoll.power(comingKind, comingWeight);
        String monster = Aquaculture.loaded() ? Hints.MONSTER : Hints.MONSTER_ALONE;
        tackle.tell(power >= CatchRoll.MONSTER ? monster : Hints.TOO_STRONG);
    }

    /**
     * Ticks the take can be struck: the hook's catch window (20-40 without one), never under {@link #TAKE_MIN}, longer or shorter
     * by the rod's sensitivity.
     */
    public int strikeWindow() {
        if (tackle.spoon()) {
            // A predator's hit is quick: no hook's window, the rod's feel only.
            return Math.max(10, SpoonStates.HIT_WINDOW + tackle.stats().strikeBonus());
        }
        HookKind hook = CatchRoll.hook(tackle.rod());
        int window = hook.maxCatchable() > 0 ? Mth.nextInt(tackle.randomSource(), hook.minCatchable(), hook.maxCatchable())
                : Mth.nextInt(tackle.randomSource(), 20, 40);
        // With Crabber's Delight: a barbed lure in the tackle box holds the take open longer.
        window = Math.max(window, CrabbersDelight.takeAtLeast(tackle.angler()));
        return Math.max(TAKE_MIN, window) + tackle.stats().strikeBonus();
    }

    /** The heading straight away from the angler, in the swim's angle (x by cosine, z by sine), a little off. */
    float awayFrom(Player holder) {
        Vec3 at = catchAt();
        return (float) Mth.atan2(at.z - holder.getZ(), at.x - holder.getX()) + (float) tackle.randomSource().triangle(0.0D, 1.2D);
    }

    /** Where the catch is: the live fish, or the float when there is none to show. */
    public Vec3 catchAt() {
        return fish != null ? fish.position() : tackle.position();
    }

    /** The fish swims off, free again; what it would have been is forgotten. */
    void letGo(double speed) {
        if (fish != null) {
            fish.release(tackle.hookPoint(), speed, tackle.angler(), tackle.fishScale());
        }
        fishGone();
    }

    /** Forgets the fish without letting it go (it died, or it is lifted out). */
    void fishGone() {
        fish = null;
        coming = null;
        tackle.getEntityData().set(TackleEntity.DATA_WEIGHT, 0.0F);
        tackle.getEntityData().set(TackleEntity.DATA_FISH, -1);
        tackle.setFlags((byte) (tackle.getEntityData().get(TackleEntity.DATA_FLAGS) & ~TackleEntity.HOLDS));
    }

    /** The live fish leaves the water: it becomes the catch on the hook (the item stays shown, by its weight). */
    void liftFish() {
        if (fish != null) {
            fish.lift();
            fish = null;
        }
        tackle.getEntityData().set(TackleEntity.DATA_FISH, -1);
        if (hidden && hooked != null && !hooked.isEmpty()) {
            // Out of the water it shows itself.
            hidden = false;
            tackle.getEntityData().set(TackleEntity.DATA_CATCH, hooked.get(0).copyWithCount(1));
        }
    }

    /** Back to the wait, the float empty on the water (a spoon swimming on); a fish that was there swims off. */
    void restart() {
        restart(0.25D);
    }

    /** Back to the wait; a fish that was there swims off at {@code speed}. */
    void restart(double speed) {
        letGo(speed);
        lureTicks = -1;
        hooked = null;
        fight = null;
        weighed = false;
        hidden = false;
        landedWith = ItemStack.EMPTY;
        comingWeight = -1.0D;
        comingKind = null;
        tackle.reelTicks = 0;
        tackle.getEntityData().set(TackleEntity.DATA_CATCH, ItemStack.EMPTY);
        tackle.getEntityData().set(TackleEntity.DATA_SIZE, 0.0F);
        tackle.getEntityData().set(TackleEntity.DATA_WEIGHT, 0.0F);
        tackle.setTension(0.0F);
        tackle.setTilt(0.0F);
        tackle.setFlags((byte) 0);
        tackle.setSide(0, 0.0F);
        // A spoon goes on where the fish left it: the retrieve goes on.
        tackle.to(tackle.spoon() ? TackleState.SPOON : TackleState.WAIT);
    }

    /**
     * Sets the hook on what is at the bait (or what the hook snagged): rolled when it came, or now when nothing was. False with
     * nothing to hook or no rod in hand: then the rod takes the tackle back.
     */
    boolean strike(Player player) {
        ItemStack inHand = AnglerLink.rodOf(tackle, player);
        if (inHand.isEmpty()) {
            return false;
        }
        List<ItemStack> rolled = coming != null ? coming : CatchRoll.roll(tackle);
        coming = null;
        if (rolled.isEmpty()) {
            return false;
        }
        if (HybridAquatic.callUp(player, CatchRoll.hook(inHand), tackle.position()) != null) {
            // Hybrid Aquatic's CreeperMagnet or ominous hook called its creature up instead of the catch: it took the bait and the
            // hook, and the line comes in.
            Landing.useBait(player, inHand, tackle.randomSource());
            Landing.useHook(player, inHand);
            tackle.guard();
            return false;
        }
        hook(rolled, inHand);
        return true;
    }

    /** The catch is on: weighed, its power from its weight, the fight against the rod's strength. Public for the tests. */
    public void hook(List<ItemStack> rolled, ItemStack withRod) {
        hooked = rolled;
        hookedAt = tackle.tickCount;
        hookedFrom = tackle.position();
        again = fish != null && LiveFish.letGoBefore(fish.entity());
        if (fish != null) {
            fish.hooked();
        }
        ItemStack first = rolled.get(0);
        TackleStats stats = TackleStats.of(withRod);
        double max = CatchRoll.maxWeight(first.getItem());
        weight = comingWeight >= 0.0D && comingKind == first.getItem() ? comingWeight
                : CatchRoll.weigh(first.getItem(), stats, tackle.angler(), tackle.waterDepth, Spot.of(tackle), tackle.randomSource());
        comingWeight = -1.0D;
        comingKind = null;
        share = max > 0.0D ? weight / max : 0.0D;
        weighed = max > 0.0D;
        fight = new FishFight(CatchRoll.power(first.getItem(), weight), stats.strength(), stats.drag(), stats.ease(), stats.grip(), tackle.pole(),
                tackle.randomSource());
        // With Starcatcher: what the angler wears or has drunk makes the fish easier, or harder, to reel in and to keep on.
        CatchEffects worn = Starcatcher.effects(tackle.angler(), ItemStack.EMPTY);
        fight.tiring(worn.stamina()).escaping(worn.slack(), worn.tearing(), worn.neverLost());
        if (tackle.hands.active()) {
            // The hand has to come to the reel yet, or the arm down again.
            fight.settling(FightStates.HAND_READY);
        }
        landedWith = withRod;
        tackle.reelTicks = TackleEntity.REEL_HOLD;
        ItemStack shown = first.copy();
        shown.setCount(1);
        ItemStack unknown = hidden ? Starcatcher.unknownCatch() : ItemStack.EMPTY;
        tackle.getEntityData().set(TackleEntity.DATA_CATCH, unknown.isEmpty() ? shown : unknown);
        tackle.getEntityData().set(TackleEntity.DATA_SIZE, (float) share);
        tackle.getEntityData().set(TackleEntity.DATA_WEIGHT, (float) weight);
        // Weighed again when the kind struck is not the one that came: the fish on the line is drawn by its own weight.
        tackle.getEntityData().set(TackleEntity.DATA_FISH_SCALE, Catches.scale(first.getItem(), weight));
        tackle.setTension(fight.tension());
        tackle.setFlags(fish != null ? TackleEntity.HOLDS : (byte) 0);
        tackle.to(TackleState.FIGHT);
        if (weighed && !tackle.hands.active()) {
            // How it is reeled in, with the first fish: junk does not fight, and tracked hands have hints of their own.
            Hints.tell(tackle.angler(), Hints.REEL);
        }
    }

    /** Ticks since the hook was set: the fight's length so far, the catch time Starcatcher's guide keeps. */
    int fightTicks() {
        return Math.max(1, tackle.tickCount - hookedAt);
    }

    /** The live fish the server leads, for the tests. */
    @Nullable
    public LiveFish liveFish() {
        return fish;
    }

    @Nullable
    public FishFight fight() {
        return fight;
    }
}
