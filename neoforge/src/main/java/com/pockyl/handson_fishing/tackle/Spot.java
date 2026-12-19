package com.pockyl.handson_fishing.tackle;

import com.pockyl.handson_fishing.port.Clamp;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;

/**
 * How good the water is where the float lies, 0 to 1: fish keep away from the angler on the bank and from the shallows, so a float
 * cast out far over deep water gets bites sooner and bigger fish than one dropped by the feet. Never by kind: the same for every fish.
 */
public final class Spot {
    /** Blocks (level) from the angler: fish shy at this distance or closer, at ease from the far one. */
    static final double SHY_NEAR = 4.0D;
    static final double SHY_FAR = 14.0D;
    /** Blocks of water under the float: shallows at this or less, deep water from the deep one. */
    static final double SHALLOW = 1.0D;
    static final double DEEP = 4.0D;
    /** How much the distance and the depth count. */
    static final double DISTANCE_SHARE = 0.65D;
    /** The wait in the worst water and in the best, against the plain wait. */
    static final double WAIT_NEAR = 2.0D;
    static final double WAIT_FAR = 0.6D;
    /** The heaviest share of a kind's range that comes in the worst water (the best: all of it), and the lean to the heavy end there. */
    static final double TOP_NEAR = 0.6D;
    static final double LEAN_FAR = 1.0D;
    /** Below this a first cast tells the angler to cast further out. */
    public static final double POOR = 0.3D;

    private Spot() {
    }

    /** The water's worth at the float now; the depth unknown counts as middling. */
    static double of(TackleEntity tackle) {
        Player angler = tackle.angler();
        double distance = angler == null ? SHY_FAR : Math.hypot(tackle.getX() - angler.getX(), tackle.getZ() - angler.getZ());
        return of(distance, tackle.waterDepth);
    }

    /** The water's worth {@code distance} blocks from the angler over {@code depth} blocks of water (NaN: unknown). */
    public static double of(double distance, double depth) {
        double far = smooth((distance - SHY_NEAR) / (SHY_FAR - SHY_NEAR));
        double deep = Double.isNaN(depth) ? 0.5D : smooth((depth - SHALLOW) / (DEEP - SHALLOW));
        return DISTANCE_SHARE * far + (1.0D - DISTANCE_SHARE) * deep;
    }

    /** How fast the wait runs out here: 0.5 in the worst water, about 1.7 in the best. */
    public static double pace(double spot) {
        return 1.0D / Mth.lerp(spot, WAIT_NEAR, WAIT_FAR);
    }

    /** The share of the kind's range that comes here at the heavy end. */
    public static double top(double spot) {
        return Mth.lerp(spot, TOP_NEAR, 1.0D);
    }

    /** The added lean toward the heavy end here. */
    public static double lean(double spot) {
        return LEAN_FAR * spot;
    }

    private static double smooth(double t) {
        double x = Clamp.clamp(t, 0.0D, 1.0D);
        return x * x * (3.0D - 2.0D * x);
    }
}
