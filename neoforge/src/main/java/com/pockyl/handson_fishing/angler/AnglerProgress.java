package com.pockyl.handson_fishing.angler;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.port.Clamp;

import java.util.ArrayList;
import java.util.List;

/**
 * A player's angling: experience, the level it makes, and the record of every kind of fish caught (how many, the heaviest, the
 * most stars). Kept in the player's persistent data (it survives death), synced to their client for the journal.
 *
 * <p>The level decides how big a fish may come: a beginner meets only the small ones of each kind, and the biggest kinds (tuna,
 * halibut) not at all; every level lets bigger ones come, then giants. It also leans every fish's weight up a little more each
 * level, so an old hand meets big fish often.
 */
public final class AnglerProgress {
    private static final String KEY = HandsOnFishing.MOD_ID + "_angler";
    private static final String XP = "xp";
    private static final String CATCHES = "catches";
    private static final String GIANTS = "giants";
    private static final String FISH = "fish";
    private static final String COUNT = "n";
    private static final String BEST = "w";
    private static final String STARS = "s";
    /** The kind landed last, marked in the journal's list; fish let go, counted. */
    private static final String LAST = "last";
    private static final String RELEASED = "released";
    /** Things that happen once to an angler: a goal's first step, a hint told. */
    private static final String FIRSTS = "firsts";
    /** Hints promised and not shown yet. */
    private static final String OWED = "hints_owed";
    /** Catches since the last giant, counted from the giants' level. */
    private static final String SINCE_GIANT = "since_giant";
    /** The longest giant landed, blocks. */
    private static final String LONGEST = "longest";
    /** Levels whose journal gates a command let pass (`/angler level set`). */
    private static final String GATES_PASSED = "gates_passed";
    /** Ticks spent with a line out, for the pace of the fishing (`/angler query`). */
    private static final String FISHING_TICKS = "fishing_ticks";
    /** A kind's fatigue (catches of it lately) and the game time it was set at. */
    private static final String FATIGUE = "f";
    private static final String FATIGUE_AT = "t";

    /** Experience to reach each level, from level 1; each level also wants its journal gate ({@link LevelGates}). */
    private static final int[] LEVELS = {0, 15, 50, 110, 200, 340, 550, 850, 1350, 2600};
    /** How fresh a kind stays: each catch of it lately pays this share of the one before, down to {@link #MIN_FRESHNESS}. */
    private static final double FRESHNESS_STEP = 0.8D;
    public static final double MIN_FRESHNESS = 0.1D;
    /** A catch of a kind is forgiven after an in-game day. */
    private static final long DAY = 24000L;
    /** Experience a kind new to the journal adds, and the first kind of a place more. */
    public static final int NEW_KIND_XP = 10;
    public static final int NEW_PLACE_XP = 25;
    /** Experience a giant adds, a monster six blocks long more, one past nine blocks more again. */
    public static final int GIANT_XP = 40;
    public static final int MONSTER_XP = 50;
    public static final int GIANT_NINE_XP = 40;
    public static final int MAX_LEVEL = LEVELS.length;
    /** The level giants start to come at. */
    public static final int GIANT_LEVEL = 7;
    /** Up to this level no fish is bigger than its kind's usual size: the first fish look ordinary. */
    public static final int START_LEVELS = 2;
    /** Catches without a giant after which the next fish the rod holds is one. */
    public static final int GIANT_PITY = 30;
    /** The chance a fish is a giant at each level from {@link #GIANT_LEVEL}, and what a trophy point adds. */
    private static final double[] GIANT_CHANCE = {0.03D, 0.06D, 0.10D, 0.15D};
    private static final double GIANT_TROPHY_CHANCE = 0.005D;
    /** How far up its kind's range of weights a fish may be at each level, from level 1. */
    private static final double[] SIZE_SHARE = {0.2D, 0.3D, 0.45D, 0.6D, 0.72D, 0.85D, 0.95D, 1.0D, 1.0D, 1.0D};
    /** The levels the big kinds start to come at: kinds whose smallest weighs this much or more stay away until then. */
    /**
     * How far up its kind's range the smallest fish that comes to each level is: small fish are a beginner's catch, and a
     * master meets only the upper part of every kind.
     */
    private static final double[] SIZE_FLOOR = {0.0D, 0.0D, 0.0D, 0.1D, 0.2D, 0.3D, 0.4D, 0.5D, 0.55D, 0.6D};
    /** From this level the small kinds (never over {@link #SMALL_KIND} lb) mostly keep away: something bigger is rolled. */
    public static final int SMALL_KINDS_LEVEL = 7;
    private static final double SMALL_KIND = 5.0D;
    public static final int BIG_KINDS_LEVEL = 3;
    public static final int BIGGEST_KINDS_LEVEL = 5;
    private static final double BIG_KIND = 15.0D;
    private static final double BIGGEST_KIND = 40.0D;

    /** What this client knows of its own player, as the server last sent it. */
    private static CompoundTag client = new CompoundTag();

    private final CompoundTag data;

    private AnglerProgress(CompoundTag data) {
        this.data = data;
    }

    /** The server's record of a player (changes write into the player's persistent data). */
    public static AnglerProgress of(Player player) {
        CompoundTag persisted = player.getPersistentData().getCompoundOrEmpty(Player.PERSISTED_NBT_TAG);
        if (!player.getPersistentData().contains(Player.PERSISTED_NBT_TAG)) {
            player.getPersistentData().put(Player.PERSISTED_NBT_TAG, persisted);
        }
        if (!persisted.contains(KEY)) {
            persisted.put(KEY, new CompoundTag());
        }
        return new AnglerProgress(persisted.getCompoundOrEmpty(KEY));
    }

    /** This client's own record. */
    public static AnglerProgress client() {
        return new AnglerProgress(client);
    }

    public static void setClient(CompoundTag data) {
        client = data;
    }

    public CompoundTag data() {
        return data;
    }

    // ---- Experience and level ----

    public int xp() {
        return data.getIntOr(XP, 0);
    }

    /**
     * The angler's level: as far as the experience reaches and every level's journal gate is open on the way (experience past a
     * closed gate waits there).
     */
    public int level() {
        int byXp = level(xp());
        int passed = data.getIntOr(GATES_PASSED, 0);
        int level = 1;
        while (level < byXp && (level + 1 <= passed || LevelGates.missing(this, level + 1).isEmpty())) {
            level++;
        }
        return level;
    }

    /** The level the experience alone reaches, gates aside. */

    public static int level(int xp) {
        int level = 1;
        while (level < MAX_LEVEL && xp >= LEVELS[level]) {
            level++;
        }
        return level;
    }

    /** Experience at the start of {@code level}. */
    public static int xpFor(int level) {
        return LEVELS[Clamp.clamp(level, 1, MAX_LEVEL) - 1];
    }

    /** How far up its kind's range (from its smallest to its largest) a fish that comes to an angler of {@code level} may be. */
    public static double sizeShare(int level) {
        return SIZE_SHARE[Clamp.clamp(level, 1, MAX_LEVEL) - 1];
    }

    /** How far up its kind's range the smallest fish that comes to an angler of {@code level} is. */
    public static double sizeFloor(int level) {
        return SIZE_FLOOR[Clamp.clamp(level, 1, MAX_LEVEL) - 1];
    }

    /** Whether a kind whose largest weighs {@code maxWeight} is too small to bother an angler of {@code level}. */
    public static boolean tooSmall(double maxWeight, int level) {
        return level >= SMALL_KINDS_LEVEL && maxWeight > 0.0D && maxWeight < SMALL_KIND;
    }

    /**
     * The heaviest smallest weight of a kind that comes to an angler of {@code level}: the big kinds (a tuna is never under 30 lb)
     * stay away from a beginner; infinite once all come.
     */
    public static double kindLimit(int level) {
        return level < BIG_KINDS_LEVEL ? BIG_KIND : level < BIGGEST_KINDS_LEVEL ? BIGGEST_KIND : Double.POSITIVE_INFINITY;
    }

    /** Whether a kind whose smallest weighs {@code minWeight} comes to an angler of {@code level}. */
    public static boolean comes(double minWeight, int level) {
        return minWeight < kindLimit(level);
    }

    /** Trophy points the level adds to the weight's lean: none at first, a point and more for a master. */
    public static double levelLean(int level) {
        return 0.12D * (level - 1);
    }

    /**
     * The chance a fish that comes is a giant: none before {@link #GIANT_LEVEL}, then 3, 6, 10 and 15% at the top level, and half
     * a percent a trophy point: an angler at the top meets one every half hour or so.
     */
    public static double giantChance(int level, int trophy) {
        if (level < GIANT_LEVEL) {
            return 0.0D;
        }
        return GIANT_CHANCE[Math.min(level - GIANT_LEVEL, GIANT_CHANCE.length - 1)] + GIANT_TROPHY_CHANCE * trophy;
    }

    /** Experience at which the longest giant is a monster of {@link #GIANT_MONSTER_LENGTH}, and at its longest. */
    public static final int GIANT_XP_MONSTER = 6000;
    public static final int GIANT_XP_FULL = 15000;
    /** How long a giant may be (blocks, mouth to tail): when giants start, at the top level, a monster, the longest. */
    public static final double GIANT_FIRST_LENGTH = 1.5D;
    public static final double GIANT_TOP_LENGTH = 3.0D;
    public static final double GIANT_MONSTER_LENGTH = 6.0D;
    public static final double GIANT_LONGEST = 12.0D;

    /**
     * The longest giant that comes to an angler with {@code xp} (blocks); 0 before giants come. 1.5 blocks at the giants' level, 3
     * at the top level, then on with experience long past it: 6 at {@link #GIANT_XP_MONSTER}, 12 at {@link #GIANT_XP_FULL}. A
     * monster many blocks long is the work of a whole fishing life.
     */
    public static double giantLength(int xp) {
        if (level(xp) < GIANT_LEVEL) {
            return 0.0D;
        }
        int first = xpFor(GIANT_LEVEL);
        int top = xpFor(MAX_LEVEL);
        if (xp < top) {
            return Mth.lerp((xp - first) / (double) (top - first), GIANT_FIRST_LENGTH, GIANT_TOP_LENGTH);
        }
        if (xp < GIANT_XP_MONSTER) {
            return Mth.lerp((xp - top) / (double) (GIANT_XP_MONSTER - top), GIANT_TOP_LENGTH, GIANT_MONSTER_LENGTH);
        }
        return Mth.lerp(Math.min(1.0D, (xp - GIANT_XP_MONSTER) / (double) (GIANT_XP_FULL - GIANT_XP_MONSTER)), GIANT_MONSTER_LENGTH,
                GIANT_LONGEST);
    }

    /** Catches since the last giant, counted from the giants' level. */
    public int sinceGiant() {
        return data.getIntOr(SINCE_GIANT, 0);
    }

    /** Experience a catch gives before its freshness: more for stars and power, a lot for a giant. */
    public static int xpFor(int stars, int power, boolean giant) {
        return baseXp(stars, power) + (giant ? GIANT_XP : 0);
    }

    /** The part of a catch's experience that fades with the kind's freshness. */
    public static int baseXp(int stars, int power) {
        return 2 + 2 * Math.max(0, stars - 1) + power;
    }

    /** A giant's own experience, never faded: more for a monster, more again past nine blocks. */
    public static int giantXp(double length) {
        return GIANT_XP + (length >= GIANT_MONSTER_LENGTH ? MONSTER_XP : 0) + (length >= 9.0D ? GIANT_NINE_XP : 0);
    }

    /**
     * How fresh a kind is to this angler at {@code time}: 1 untouched, 0.8 to the power of its catches lately, at least
     * {@link #MIN_FRESHNESS}; each catch is forgiven an in-game day after.
     */
    public double freshness(Item kind, long time) {
        return Math.max(MIN_FRESHNESS, Math.pow(FRESHNESS_STEP, fatigue(kind, time)));
    }

    /** The catches of a kind lately, as they wear off with time. */
    public double fatigue(Item kind, long time) {
        Identifier id = BuiltInRegistries.ITEM.getKey(kind);
        CompoundTag fish = data.getCompoundOrEmpty(FISH);
        if (id == null || !fish.contains(id.toString())) {
            return 0.0D;
        }
        CompoundTag one = fish.getCompoundOrEmpty(id.toString());
        return Math.max(0.0D, one.getDoubleOr(FATIGUE, 0.0D) - Math.max(0L, time - one.getLongOr(FATIGUE_AT, 0L)) / (double) DAY);
    }

    /** The longest giant landed, blocks; 0 before the first. */
    public double longestGiant() {
        return data.getDoubleOr(LONGEST, 0.0D);
    }

    /** Lets every journal gate up to {@code level} pass (a command setting the level outright). */
    public void passGates(int level) {
        data.putInt(GATES_PASSED, level);
    }

    /** Ticks spent with a line out. */
    public long fishingTicks() {
        return data.getLongOr(FISHING_TICKS, 0L);
    }

    public void addFishingTicks(long ticks) {
        data.putLong(FISHING_TICKS, fishingTicks() + ticks);
    }

    // ---- The record ----

    public int catches() {
        return data.getIntOr(CATCHES, 0);
    }

    public int giants() {
        return data.getIntOr(GIANTS, 0);
    }

    /** How many kinds were caught. */
    public int kinds() {
        return data.getCompoundOrEmpty(FISH).size();
    }

    /** How many of {@code kinds} were caught (the journal's count: fish it does not list are left out). */
    public int kindsOf(List<Item> kinds) {
        int caught = 0;
        for (Item kind : kinds) {
            caught += record(kind) != null ? 1 : 0;
        }
        return caught;
    }

    /** Every kind caught, as items (kinds whose mod is gone left out). */
    public List<Item> caughtKinds() {
        List<Item> kinds = new ArrayList<>();
        for (String key : data.getCompoundOrEmpty(FISH).keySet()) {
            Identifier id = Identifier.tryParse(key);
            Item item = id == null ? null : BuiltInRegistries.ITEM.getValue(id);
            if (item != null && item != Items.AIR) {
                kinds.add(item);
            }
        }
        return kinds;
    }

    /** The record of one kind; null when it was never caught. */
    @Nullable
    public Record record(Item kind) {
        Identifier id = BuiltInRegistries.ITEM.getKey(kind);
        CompoundTag fish = data.getCompoundOrEmpty(FISH);
        if (id == null || !fish.contains(id.toString())) {
            return null;
        }
        CompoundTag one = fish.getCompoundOrEmpty(id.toString());
        return new Record(one.getIntOr(COUNT, 0), one.getDoubleOr(BEST, 0.0D), one.getIntOr(STARS, 0));
    }

    /** One kind caught: how many, the heaviest, the most stars. */
    public record Record(int count, double best, int stars) {
    }

    /** The most stars any catch had. */
    public int bestStars() {
        int best = 0;
        CompoundTag fish = data.getCompoundOrEmpty(FISH);
        for (String key : fish.keySet()) {
            best = Math.max(best, fish.getCompoundOrEmpty(key).getIntOr(STARS, 0));
        }
        return best;
    }

    /** The heaviest catch of all, pounds. */
    public double heaviest() {
        double best = 0.0D;
        CompoundTag fish = data.getCompoundOrEmpty(FISH);
        for (String key : fish.keySet()) {
            best = Math.max(best, fish.getCompoundOrEmpty(key).getDoubleOr(BEST, 0.0D));
        }
        return best;
    }

    /**
     * What one catch changed: the experience it paid, the level before and after, whether its kind and its place were new to the
     * journal, whether it was the heaviest of its kind yet, and how fresh its kind was (1 for a record: it pays in full).
     */
    public record Landed(int xp, int levelBefore, int levelAfter, boolean newKind, boolean newBest, boolean newPlace, double freshness) {
    }

    /** A fish landed: its experience, and the record of its kind (the tests: no time, a giant of the first length). */
    public Landed add(Item kind, double weight, int stars, int power, boolean giant) {
        return add(kind, weight, stars, power, giant ? GIANT_FIRST_LENGTH : 0.0D, true, 0L);
    }

    /**
     * A fish landed at {@code time}: {@code giantLength} its length in blocks when it is a giant, else 0. It pays its stars and power
     * times its kind's freshness (in full when it is the heaviest of its kind yet), then what never fades: a kind new to the journal,
     * the first of its place, a giant. {@code paid}: false for a fish let go before and caught again, which the journal counts as a
     * catch but pays nothing for and does not count as another giant. Every catch tires its kind.
     */
    public Landed add(Item kind, double weight, int stars, int power, double giantLength, boolean paid, long time) {
        int before = level();
        boolean giant = giantLength > 0.0D;
        if (giant && paid) {
            data.putInt(SINCE_GIANT, 0);
        } else if (before >= GIANT_LEVEL) {
            data.putInt(SINCE_GIANT, sinceGiant() + 1);
        }
        Identifier id = BuiltInRegistries.ITEM.getKey(kind);
        CompoundTag fish = data.getCompoundOrEmpty(FISH);
        String key = id == null ? "" : id.toString();
        boolean newKind = id != null && !fish.contains(key);
        boolean newPlace = newKind && FishGuide.listed(kind) && !placeFished(FishGuide.habitat(kind));
        CompoundTag one = fish.getCompoundOrEmpty(key);
        boolean heaviest = weight > one.getDoubleOr(BEST, 0.0D);
        double freshness = heaviest ? 1.0D : freshness(kind, time);
        int gained = 0;
        if (paid) {
            gained = rounded(baseXp(stars, power) * freshness, weight) + (newKind ? NEW_KIND_XP : 0) + (newPlace ? NEW_PLACE_XP : 0)
                    + (giant ? giantXp(giantLength) : 0);
            if (giant) {
                data.putInt(GIANTS, giants() + 1);
                data.putDouble(LONGEST, Math.max(longestGiant(), giantLength));
            }
        }
        data.putInt(XP, xp() + gained);
        data.putInt(CATCHES, catches() + 1);
        if (id != null) {
            tire(one, kind, time);
            one.putInt(COUNT, one.getIntOr(COUNT, 0) + 1);
            if (heaviest) {
                one.putDouble(BEST, Math.round(weight * 100.0D) / 100.0D);
            }
            one.putInt(STARS, Math.max(one.getIntOr(STARS, 0), stars));
            fish.put(key, one);
            data.put(FISH, fish);
            data.putString(LAST, key);
        }
        return new Landed(gained, before, level(), newKind, heaviest && !newKind, newPlace, freshness);
    }

    /**
     * A fish of {@code kind} and {@code stars} let go at {@code time}: half the experience its catch gave, by its kind's freshness,
     * counted; it tires its kind as a catch does. The experience gained.
     */
    public int release(Item kind, int stars, double weight, long time) {
        int gained = Math.max(1, rounded(baseXp(stars, 0) / 2.0D * freshness(kind, time), weight));
        data.putInt(XP, xp() + gained);
        data.putInt(RELEASED, released() + 1);
        Identifier id = BuiltInRegistries.ITEM.getKey(kind);
        CompoundTag fish = data.getCompoundOrEmpty(FISH);
        if (id != null && fish.contains(id.toString())) {
            CompoundTag one = fish.getCompoundOrEmpty(id.toString());
            tire(one, kind, time);
            fish.put(id.toString(), one);
            data.put(FISH, fish);
        }
        return gained;
    }

    /** One more catch of the kind lately. */
    private void tire(CompoundTag one, Item kind, long time) {
        double now = fatigue(kind, time);
        one.putDouble(FATIGUE, now + 1.0D);
        one.putLong(FATIGUE_AT, time);
    }

    /** Whether a kind of {@code place} was caught before. */
    private boolean placeFished(FishGuide.Habitat place) {
        for (Item kind : FishGuide.kinds()) {
            if (FishGuide.habitat(kind) == place && record(kind) != null) {
                return true;
            }
        }
        return false;
    }

    /** {@code value} rounded down or up by a fraction fixed by {@code weight}: a tired kind still pays now and then. */
    private static int rounded(double value, double weight) {
        int whole = (int) Math.floor(value);
        long mixed = Double.doubleToLongBits(weight) * 0x9E3779B97F4A7C15L;
        return whole + ((mixed >>> 11) * 0x1.0p-53 < value - whole ? 1 : 0);
    }

    public int released() {
        return data.getIntOr(RELEASED, 0);
    }

    /** Whether {@code what} has happened to this angler ({@link FirstSteps}, {@link Hints}). */
    public boolean did(String what) {
        return data.getCompoundOrEmpty(FIRSTS).getBooleanOr(what, false);
    }

    /** Marks {@code what} as happened; true the first time. */
    public boolean first(String what) {
        CompoundTag firsts = data.getCompoundOrEmpty(FIRSTS);
        if (firsts.getBooleanOr(what, false)) {
            return false;
        }
        firsts.putBoolean(what, true);
        data.put(FIRSTS, firsts);
        return true;
    }

    /** Hints that wait to be shown to this angler ({@link Hints}). */
    public List<String> owed() {
        return List.copyOf(data.getCompoundOrEmpty(OWED).keySet());
    }

    public boolean owes(String hint) {
        return data.getCompoundOrEmpty(OWED).getBooleanOr(hint, false);
    }

    public void owe(String hint) {
        CompoundTag owed = data.getCompoundOrEmpty(OWED);
        owed.putBoolean(hint, true);
        data.put(OWED, owed);
    }

    /** The hint is owed no more; whether it was. */
    public boolean paid(String hint) {
        if (!owes(hint)) {
            return false;
        }
        data.getCompoundOrEmpty(OWED).remove(hint);
        return true;
    }

    /** The id of the kind landed last; empty before the first. */
    public String last() {
        return data.getStringOr(LAST, "");
    }

    /** Forgets everything: experience and the whole record (a command). */
    public void reset() {
        for (String key : java.util.List.copyOf(data.keySet())) {
            data.remove(key);
        }
    }

    /** Sets the experience outright (a command, the tests). */
    public void setXp(int xp) {
        data.putInt(XP, Math.max(0, xp));
    }
}
