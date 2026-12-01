package com.pockyl.handson_fishing.rod;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import com.pockyl.handson_fishing.HandsOnFishing;

/**
 * What a rod is like to fish with, summed from its parts ({@link TackleStats}). Rated stats run 0 to {@link #MAX} around a
 * plain rod's {@link #NEUTRAL}; strength is the blank's own number; luck and trophy start at none and only parts add them.
 * What a point does is in {@link TackleStats}.
 */
public enum Stat {
    /** How big a fish the rod holds: longer pulls and more of the reel's pull gained, and big fish take the bait. */
    STRENGTH(false),
    /** How long the reel's drag lets a pull last before it slips. Reels only. */
    DRAG(true),
    /** How fast the reel brings the line in. Reels only. */
    RETRIEVE(true),
    /** How far the float flies. */
    CAST(true),
    /** How clearly a bite shows: deeper nibbles, a longer moment to strike. */
    SENSITIVITY(true),
    /** How rarely a fish that came turns away from the bait. */
    STEALTH(true),
    /** How kind the fight is to the hands: the line eases sooner between pulls. */
    COMFORT(true),
    /** How soon something comes. */
    BITE(true),
    /** Better loot, as Luck of the Sea. */
    LUCK(false),
    /** Bigger fish of their kind. */
    TROPHY(false);

    /** A plain rod's rated stat. */
    public static final int NEUTRAL = 3;
    /** The top of every stat's scale, strength's too. */
    public static final int MAX = 6;

    private final boolean rated;

    Stat(boolean rated) {
        this.rated = rated;
    }

    /** Whether the stat runs around {@link #NEUTRAL} (else it is strength, or a bonus that starts at none). */
    public boolean rated() {
        return rated;
    }

    /** Whether only a reel gives it, so a rod without one has none. */
    public boolean reelOnly() {
        return this == DRAG || this == RETRIEVE;
    }

    /** Whether it is a bonus shown only when a part gives it. */
    public boolean bonus() {
        return this == LUCK || this == TROPHY;
    }

    public String key() {
        return "stat." + HandsOnFishing.MOD_ID + "." + name().toLowerCase(java.util.Locale.ROOT);
    }

    public MutableComponent title() {
        return Component.translatable(key());
    }
}
