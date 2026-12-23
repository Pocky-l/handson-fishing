package com.pockyl.handson_fishing.tackle;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.port.Clamp;

/**
 * What tracked hands (VR) do at one tackle, as the server last heard it: where the rod's tip is, the crank turned, the rod held over,
 * the catch waited for. Each thing heard goes stale by itself, as a use of the rod does, so a client that falls silent holds
 * nothing up. While the hands are heard of, the line is theirs alone and no button works it ({@link #active}).
 */
final class HandLine {
    /** Ticks a message about the hands holds: the turn of the reel after one use. */
    private static final int HOLDS = TackleEntity.REEL_HOLD;
    /** Ticks the word that the catch is taken by hand holds: a hanging catch outlasts a hiccup of the network. */
    private static final int TAKES_HOLD = 40;
    /** Ticks without a word after which the hands are taken to be gone (the headset off, seated): a client with hands tells every fourth. */
    static final int ACTIVE = 20;

    /** Hands were at work on this line: it stays theirs, whether they move now or not. */
    private boolean worked;
    private int age = Integer.MAX_VALUE;
    private float heading;
    private float share;
    private boolean takes;
    /** The rod's tip less the angler's eyes. */
    @Nullable
    private Vec3 tip;
    /** The rod's way as far as its sweep has been counted, or null when it is not followed. */
    @Nullable
    private Float followed;
    /** Ticks in a row the crank has been turned. */
    private int turned;
    /** Ticks a strike made before anything was at the hook still counts: a hand that saw it coming, or heard of it late. */
    static final int EARLY = 6;
    private int sinceStrike = Integer.MAX_VALUE;
    /** What the crank was worth in the ticks of the last second, for the log. */
    private final float[] shares = new float[20];
    private int ticks;

    /** {@code newTip}: null when it is nowhere it may be, then the last one stands. */
    void work(float newHeading, float newShare, boolean takesByHand, @Nullable Vec3 newTip) {
        worked = true;
        age = 0;
        heading = newHeading;
        share = newShare;
        takes = takesByHand;
        tip = newTip == null ? tip : newTip;
    }

    /** The rod was lifted for a strike with nothing at the hook yet. */
    void struck() {
        sinceStrike = 0;
    }

    /** Whether it was, a moment ago; asked once. */
    boolean takeStrike() {
        boolean early = active() && sinceStrike <= EARLY;
        sinceStrike = early ? Integer.MAX_VALUE : sinceStrike;
        return early;
    }

    /** The most the crank was worth in a tick of the last second. */
    float lately() {
        float most = share();
        for (float each : shares) {
            most = Math.max(most, each);
        }
        return most;
    }

    /** The line was cast by hand. */
    void cast() {
        worked = true;
        age = 0;
    }

    /** A tick is over. */
    void tick() {
        turned = share() > 0.0F ? turned + 1 : 0;
        shares[ticks++ % shares.length] = share();
        sinceStrike = sinceStrike == Integer.MAX_VALUE ? sinceStrike : sinceStrike + 1;
        if (age < Integer.MAX_VALUE) {
            age++;
        }
        if (age >= HOLDS) {
            followed = null;
        }
    }

    boolean worked() {
        return worked;
    }

    /** Whether the hands work the line now: then the buttons do not. */
    boolean active() {
        return worked && age < ACTIVE;
    }

    /** The rod's tip less the angler's eyes; null when no hand tells of it. */
    @Nullable
    Vec3 tip() {
        return active() ? tip : null;
    }

    /** What the turning of the crank is worth now against a held use, 0 to 1. */
    float share() {
        return age < HOLDS ? share : 0.0F;
    }

    int turned() {
        return turned;
    }

    /** Whether the hand is to take the catch off the hook. */
    boolean takes() {
        return takes && age < TAKES_HOLD;
    }

    /**
     * Degrees the rod was swept this tick, or null when nothing is heard of it (then the look counts). While a sweep {@code counts}
     * the rod is followed no faster than a tick allows, so a quick sweep counts over the ticks after it, however its messages
     * arrive; else it is only kept up with.
     */
    @Nullable
    Float sweep(boolean counts) {
        if (age >= HOLDS) {
            return null;
        }
        if (followed == null || !counts) {
            followed = heading;
            return 0.0F;
        }
        float step = Clamp.clamp(Mth.wrapDegrees(heading - followed), -FishFight.SIDE_STEP, FishFight.SIDE_STEP);
        followed = Mth.wrapDegrees(followed + step);
        return step;
    }
}
