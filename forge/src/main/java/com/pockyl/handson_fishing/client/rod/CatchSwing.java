package com.pockyl.handson_fishing.client.rod;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import com.pockyl.diegesis.api.client.WorldHands;

import java.util.HashMap;
import java.util.Map;

/**
 * The landed catch hanging from the rod's tip on the line, as a pendulum: once it is out of the water it falls in under the tip
 * and swings there, lagging behind as the angler turns and settling. Per bobber, stepped once a frame by the frame's real time
 * (the tip is known only while drawing); a client's own, the server does not know where the tip is.
 */
public final class CatchSwing {
    /** Blocks from the tip to the float's tie point while the catch hangs. */
    public static final double LINE = 0.4D;
    /** Blocks a second squared the catch falls by. */
    private static final double GRAVITY = 14.0D;
    /** Share of its speed the swing keeps a second: it settles in two or three seconds. */
    private static final double KEEP = 0.25D;
    /** A tracked hand held out for the catch (VR): how strongly it is drawn over, how it settles there, seconds the line follows in. */
    private static final double DRAWN = 64.0D;
    private static final double SETTLES = 14.0D;
    private static final double PAYS_OUT = 0.15D;
    /** A frame longer than this (a hitch, a pause) is stepped as this long. */
    private static final double MAX_STEP = 0.05D;
    private static final Map<Integer, CatchSwing> SWINGS = new HashMap<>();

    private Vec3 at;
    private Vec3 speed = Vec3.ZERO;
    private double line = LINE;
    private long last;

    /** Where a hand held out for the catch would have the float's tie point, and how much of the way it goes there (0 to 1). */
    public record Pull(Vec3 tie, double share) {
        public static final Pull NONE = new Pull(Vec3.ZERO, 0.0D);
    }

    private CatchSwing(Vec3 at) {
        this.at = at;
        this.last = System.nanoTime();
    }

    /**
     * Where the float's tie point hangs this frame, for bobber {@code id}: from {@code from} (where the server's swing out of the
     * water left it) on its first frame, then under {@code tip}, or drawn over to a hand ({@code pull}).
     */
    static Vec3 hang(int id, Vec3 from, Vec3 tip, Pull pull) {
        if (SWINGS.size() > 16 && !SWINGS.containsKey(id)) {
            // Swings of bobbers removed mid-show.
            SWINGS.clear();
        }
        CatchSwing swing = SWINGS.computeIfAbsent(id, key -> new CatchSwing(from));
        return swing.step(tip, pull);
    }

    /** A push to the swing of bobber {@code id}, in blocks a second. */
    public static void kick(int id, Vec3 push) {
        CatchSwing swing = SWINGS.get(id);
        if (swing != null) {
            swing.speed = swing.speed.add(push);
        }
    }

    /** The swing of bobber {@code id} is over (the catch landed, or it went back in the water). */
    static void end(int id) {
        SWINGS.remove(id);
    }

    private Vec3 step(Vec3 tip, Pull pull) {
        if (!WorldHands.isFirstEye()) {
            // VR draws the frame once more for the other eye: the same swing.
            return at;
        }
        long now = System.nanoTime();
        double dt = Math.min(MAX_STEP, (now - last) / 1.0E9D);
        last = now;
        if (dt <= 0.0D) {
            return at;
        }
        double share = pull.share();
        speed = speed.add(0.0D, -GRAVITY * (1.0D - share) * dt, 0.0D).scale(Math.pow(KEEP, dt));
        if (share > 0.0D) {
            speed = speed.add(pull.tie().subtract(at).scale(DRAWN * share * dt)).scale(Math.exp(-SETTLES * share * dt));
        }
        double wants = share > 0.0D ? Mth.lerp(share, LINE, pull.tie().distanceTo(tip)) : LINE;
        line += (wants - line) * (1.0D - Math.exp(-dt / PAYS_OUT));
        Vec3 next = at.add(speed.scale(dt));
        Vec3 out = next.subtract(tip);
        double length = out.length();
        if (length > line && length > 1.0E-6D) {
            // The line holds it: back onto the circle, and the speed along the line is gone.
            Vec3 along = out.scale(1.0D / length);
            next = tip.add(along.scale(line));
            double outward = speed.dot(along);
            if (outward > 0.0D) {
                speed = speed.subtract(along.scale(outward));
            }
        }
        at = next;
        return at;
    }
}
