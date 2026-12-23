package com.pockyl.handson_fishing.hands;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import com.pockyl.handson_fishing.port.Clamp;

/**
 * A tracked hand (VR) reaching for the catch that hangs from the rod: how the catch comes to it, and when it is within its grasp. The
 * rod's tip is a metre from the palm, so held level it has the catch hang where no arm reaches. Raised, it brings the catch in by
 * itself; and a hand held out for the catch has it swing over on its line, as an angler lets a fish swing to the hand. Lengths are
 * metres of the player; {@code scale} is the VR mod's world scale (blocks a metre).
 */
public final class CatchReach {
    /** Metres round the catch at which a shutting hand has it. */
    public static final double GRASP = 0.3D;
    /**
     * Metres between the hand and the catch hanging plumb at which it begins to swing over, and at which it comes all the way: a hand
     * held out for it has it come whenever the rod is raised a little (15 degrees).
     */
    public static final double COMES_FROM = 1.45D;
    public static final double COMES_ALL = 1.3D;
    /**
     * Metres from the head toward the catch, along the ground, at which a hand begins to count as held out for it, and does in full. One
     * hanging at the side or resting by the hip is not: the catch hangs plumb until it is wanted.
     */
    public static final double OUT_FROM = 0.25D;
    public static final double OUT_ALL = 0.4D;
    /** How far off the plumb the line leans at most (degrees), and metres of it over the float at the least and the most. */
    public static final double LEANS = 60.0D;
    public static final double SHORTEST = 0.15D;
    public static final double LONGEST = 0.9D;

    private CatchReach() {
    }

    /** How much of the way a catch hanging plumb at {@code plumb} swings over to the hand at {@code palm}, 0 to 1. */
    public static double comes(Vec3 head, Vec3 palm, Vec3 plumb, double scale) {
        Vec3 to = plumb.subtract(head).multiply(1.0D, 0.0D, 1.0D);
        double out = to.lengthSqr() < 1.0E-6D ? 0.0D : palm.subtract(head).dot(to.normalize()) / scale;
        return eased((COMES_FROM - plumb.distanceTo(palm) / scale) / (COMES_FROM - COMES_ALL)) * eased((out - OUT_FROM) / (OUT_ALL - OUT_FROM));
    }

    private static double eased(double share) {
        double clamped = Clamp.clamp(share, 0.0D, 1.0D);
        return clamped * clamped * (3.0D - 2.0D * clamped);
    }

    /**
     * Where the float is tied for the catch to be nearest to {@code palm}, all in the world: the catch hangs {@code below} blocks
     * further down the same line from {@code tip}.
     */
    public static Vec3 tie(Vec3 tip, Vec3 palm, double below, double scale) {
        Vec3 to = palm.subtract(tip);
        double level = to.horizontalDistance();
        double lean = Math.min(Mth.atan2(level, -to.y), LEANS * Mth.DEG_TO_RAD);
        Vec3 aside = level < 1.0E-6D ? Vec3.ZERO : new Vec3(to.x / level, 0.0D, to.z / level);
        Vec3 way = aside.scale(Math.sin(lean)).add(0.0D, -Math.cos(lean), 0.0D);
        return tip.add(way.scale(Clamp.clamp(to.dot(way) - below, SHORTEST * scale, LONGEST * scale)));
    }

    /** Whether a hand at {@code palm} has the catch that is {@code length} by {@code thick} blocks, its middle and the way it hangs given. */
    public static boolean grasps(Vec3 palm, Vec3 middle, Vec3 way, double length, double thick, double scale) {
        double along = Clamp.clamp(palm.subtract(middle).dot(way), -length / 2.0D, length / 2.0D);
        return palm.distanceTo(middle.add(way.scale(along))) <= GRASP * scale + thick / 2.0D;
    }
}
