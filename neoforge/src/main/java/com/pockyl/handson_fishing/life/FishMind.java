package com.pockyl.handson_fishing.life;

import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.entity.animal.fish.WaterAnimal;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.tackle.LiveFish;

import java.util.Collections;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * What one living fish keeps in mind on the server: its school, a fright it is fleeing, when it may next gulp, feed, leap or hunt,
 * and what it did last. Kept beside the entity, never saved: a fish loaded again simply starts afresh.
 */
public final class FishMind {
    /**
     * Fish that live in the water: they gulp air, leap, flee in bursts. Vanilla's and Aquaculture's water fish and
     * Starcatcher's stand-in; big swimmers a pack adds that are no {@code AbstractFish} only hunt ({@link FishLife}).
     */
    public static final TagKey<EntityType<?>> LIVELY = TagKey.create(Registries.ENTITY_TYPE, HandsOnFishing.id("lively"));
    /** Lively kinds that swim in schools of their own kind. The rest of the lively ones are loners. */
    public static final TagKey<EntityType<?>> SCHOOLS = TagKey.create(Registries.ENTITY_TYPE, HandsOnFishing.id("schools"));
    /** Kinds that dash into a school of smaller fish. */
    public static final TagKey<EntityType<?>> PREDATORS = TagKey.create(Registries.ENTITY_TYPE, HandsOnFishing.id("predators"));
    /** Kinds that feed at the bottom, stirring up silt and sending bubbles up. */
    public static final TagKey<EntityType<?>> BOTTOM_FEEDERS = TagKey.create(Registries.ENTITY_TYPE, HandsOnFishing.id("bottom_feeders"));

    private static final Map<WaterAnimal, FishMind> MINDS = new WeakHashMap<>();
    /** Fish held at a slant now, or easing back level. */
    private static final Set<WaterAnimal> TILTED = Collections.newSetFromMap(new WeakHashMap<>());
    /** How far a fish tilts at most, and how fast it changes its slant, degrees a tick. */
    private static final float TILT_MOST = 55.0F;
    private static final float TILT_RATE = 6.0F;

    @Nullable
    School school;
    long nextJoin;

    /**
     * Its kind: its entity type, or for a stand-in dressed as many kinds (Starcatcher's) the item it wears. Schools gather and
     * predators hunt by it. Its roles are read once from the tags as it comes to life ({@link Roles}).
     */
    Object kind;
    /** How big its kind is, as a body's width in blocks: a predator hunts only a school of smaller ones. */
    float size;
    boolean schools;
    boolean predator;
    boolean bottomFeeder;

    /** How much thought it gets ({@link Attention}): its tier, when it looks round next, looks held at a lower tier, in sight. */
    Attention.Tier tier = Attention.Tier.NEAR;
    long nextLook;
    int lower;
    boolean sighted;

    /** A fright: until when the fish flees, and from where. */
    long startledUntil;
    Vec3 startledFrom = Vec3.ZERO;
    /** Its own turn off straight away from the fright, degrees: a school bursts apart, not off in a line. */
    float startleTurn;

    long nextGulp;
    long nextFeed;
    long nextLeap;
    long nextHunt;

    /** Asked to do it now, without waiting for its chance: a predator makes a fish leap; the tests ask the rest. */
    boolean wantGulp;
    boolean wantFeed;
    boolean wantLeap;
    boolean wantHunt;
    /** What a leap asked of it flees from, or null for a leap of its own. */
    @Nullable
    Vec3 leapFrom;

    /** Game time of what it did last, 0 for never: for the tests. */
    long lastGulp;
    long lastFeed;
    long lastLeap;
    long lastHunt;
    long lastStartle;
    /** Game time it last took a crumb of thrown food. */
    long lastFed;

    /** The slant it wants and the one it has, degrees as the game's pitch: down is plus. */
    private float tiltWanted;
    private float tilt;

    private FishMind() {
    }

    public static FishMind of(WaterAnimal fish) {
        return MINDS.computeIfAbsent(fish, any -> new FishMind());
    }

    /** Forgets a fish gone from the world, and takes it out of its school, so nothing keeps it (or its level) alive. */
    static void forget(WaterAnimal fish) {
        FishMind mind = MINDS.remove(fish);
        TILTED.remove(fish);
        if (mind != null && mind.school != null && fish instanceof AbstractFish member) {
            mind.school.leave(member);
        }
    }

    /** Tilts the fish nose down by {@code degrees} (up when minus), eased in: 0 levels it again. */
    static void tilt(WaterAnimal fish, float degrees) {
        of(fish).tiltWanted = Math.max(-TILT_MOST, Math.min(TILT_MOST, degrees));
        TILTED.add(fish);
    }

    /**
     * Gives each tilted fish its slant as its pitch, once every fish has moved this tick: its own look control levels a fish at
     * every move, so the slant is put back after it, and the trackers send it with the fish's next move.
     */
    static void applyTilts(Level level) {
        for (Iterator<WaterAnimal> it = TILTED.iterator(); it.hasNext(); ) {
            WaterAnimal fish = it.next();
            FishMind mind = MINDS.get(fish);
            if (mind == null || fish.isRemoved()) {
                it.remove();
                continue;
            }
            if (fish.level() != level) {
                continue;
            }
            float step = Math.max(-TILT_RATE, Math.min(TILT_RATE, mind.tiltWanted - mind.tilt));
            mind.tilt += step;
            fish.setXRot(mind.tilt);
            if (mind.tiltWanted == 0.0F && Math.abs(mind.tilt) < 0.01F) {
                mind.tilt = 0.0F;
                fish.setXRot(0.0F);
                it.remove();
            }
        }
    }

    /** Whether this fish has a mind of ours: it lives in the water. */
    public static boolean has(WaterAnimal fish) {
        return MINDS.containsKey(fish);
    }

    /** Whether a fish of this kind lives in the water as ours do. */
    public static boolean lively(WaterAnimal fish) {
        return fish.getType().builtInRegistryHolder().is(LIVELY);
    }

    /** Its kind ({@link #kind}): the same object for every fish of one kind; null for a fish with no mind of ours. */
    @Nullable
    static Object kind(WaterAnimal fish) {
        FishMind mind = MINDS.get(fish);
        return mind == null ? null : mind.kind;
    }

    /** Its kind: an entity type, or the item a stand-in wears. */
    public Object kind() {
        return kind;
    }

    public boolean schools() {
        return schools;
    }

    public boolean predator() {
        return predator;
    }

    public boolean bottomFeeder() {
        return bottomFeeder;
    }

    /** Free to live: alive, its own mind on, not led by a tackle, not one that swam in for a bait. */
    public static boolean free(WaterAnimal fish) {
        return fish.isAlive() && !fish.isNoAi() && !LiveFish.held(fish) && !LiveFish.summoned(fish);
    }

    boolean startled(long now) {
        return startledUntil > now;
    }

    @Nullable
    public School school() {
        return school;
    }

    public long lastGulp() {
        return lastGulp;
    }

    public long lastFeed() {
        return lastFeed;
    }

    public long lastLeap() {
        return lastLeap;
    }

    public long lastHunt() {
        return lastHunt;
    }

    public long lastFed() {
        return lastFed;
    }

    public long lastStartle() {
        return lastStartle;
    }

    /** Makes the fish gulp, feed, leap or hunt at its next chance, as if its time had come (the tests). */
    public void wantGulp() {
        wantGulp = true;
    }

    public void wantFeed() {
        wantFeed = true;
    }

    public void wantLeap() {
        wantLeap = true;
    }

    public void wantHunt() {
        wantHunt = true;
    }
}
