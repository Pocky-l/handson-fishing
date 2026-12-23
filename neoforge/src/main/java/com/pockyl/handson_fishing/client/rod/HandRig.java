package com.pockyl.handson_fishing.client.rod;

import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import com.pockyl.diegesis.api.client.WorldHands;
import com.pockyl.handson_fishing.hands.RodBench;
import com.pockyl.handson_fishing.hands.RodBench.Hung;
import com.pockyl.handson_fishing.look.RodLayout;
import com.pockyl.handson_fishing.rod.RodParts;
import com.pockyl.handson_fishing.port.Clamp;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The rig of a rod in a tracked hand (VR) while the rod is built there. The tip is a metre from the hand, so the line leaves the blank
 * at the guide ahead of the reel and hangs there: one line from the reel to its end, the float on it, the hook under the float and the
 * bait on the hook, or the spoon. As the building begins the point where it leaves the rod runs down from the tip, and back as it
 * ends: {@link #share} is how far on the way it is. Every place hangs where it does whether something is there or not, for the
 * see-through parts: the line without a hook goes on to where the hook is tied.
 */
public final class HandRig {
    /** Seconds the rig takes to the hand and back. */
    private static final float TIME = 0.45F;
    private static final int SEGMENTS = 2;
    /** How wide the line is while the rod is built, of its own width: a whole pixel is four centimetres here and hid the hook. */
    private static final float THIN = 0.5F;
    /** Seconds the place where the line leaves the blank takes to follow the wrist, and the hook to follow a taller float. */
    private static final double SIDE_EVEN = 0.12D;
    /** A guide nearer than this under where the line leaves the rod is not gone through. */
    private static final float GUIDE = 0.5F;

    private final Vector3f[] ends = new Vector3f[Hung.values().length];
    private final Vector3f[] ups = new Vector3f[ends.length];
    private final Vector3f side = new Vector3f(-1.0F, 0.0F, 0.0F);
    private LineRope rope = rope();
    /** Where the line leaves the rod now: how far along it, and the point there (the bend in it). */
    private float along;
    private Vector3f leaves = new Vector3f();
    /** The line between there and the float's tie, the float's foot, the end of the line. */
    private Vector3f middle = new Vector3f();
    private Vector3f foot = new Vector3f();
    private Vector3f last = new Vector3f();
    private Vector3f knot = new Vector3f();
    private float leavesAt;
    private float aside;
    private float toHook;
    private float open;

    /** The rod the rig is on, as it lies this frame. */
    public interface Rod {
        Vec3 world(Vector3f pixels);

        Vector3f pixels(Vec3 world);

        /** A pixel of the rod in pixels of the world. */
        float pixel();

        @Nullable
        RodBend bend();
    }

    /** How far the rig is at the hand: 0 it hangs from the tip as ever, 1 it is all there. */
    public float share() {
        return open * open * (3.0F - 2.0F * open);
    }

    /** Whether the rig hangs from the tip as ever, and {@link Hanging} has it. */
    boolean away() {
        return open <= 0.0F;
    }

    /** Once a frame before anything is drawn, the rod being where it is this frame; {@code tip}: its bent tip in the world. */
    public void frame(Rod rod, RodParts parts, Player angler, InteractionHand hand, Vec3 tip, boolean building, double dt) {
        boolean wasAway = away();
        open = Clamp.clamp(open + (float) (building ? dt : -dt) / TIME, 0.0F, 1.0F);
        if (away()) {
            if (!wasAway) {
                giveBack(parts, angler, hand);
            }
            return;
        }
        Vector3f down = rod.pixels(tip.add(0.0D, -1.0D, 0.0D)).sub(rod.pixels(tip)).normalize();
        float floatBottom = parts.bobber() && !parts.spoon() ? Hanging.floatBottom(parts) : 0.0F;
        float even = wasAway ? 1.0F : (float) (1.0D - Math.exp(-dt / SIDE_EVEN));
        Vector3f low = RodBench.side(down);
        side.lerp(low, even);
        if (side.lengthSquared() < 1.0E-4F) {
            side.set(low);
        }
        side.normalize();
        leavesAt = Mth.lerp(even, leavesAt, RodBench.leaves(down));
        aside = Mth.lerp(even, aside, RodBench.aside(down));
        toHook = Mth.lerp(even, toHook, RodBench.toHook(floatBottom));
        float pixel = rod.pixel() / 16.0F;
        float share = share();
        Vector3f straight = brought(leavesAt, aside, share);
        along = straight.y;
        leaves = bent(rod, straight);
        knot = bent(rod, brought(RodBench.KNOT, RodBench.KNOT_ASIDE, share));
        float atTip = Hanging.toFloat(parts);
        float underFloat = Mth.lerp(share, RodLayout.HOOK_DROP, toHook - floatBottom);
        Vec3 at = rod.world(leaves);
        long now = System.nanoTime();
        Vec3[] from = wasAway ? Hanging.ends(angler, hand) : null;
        if (wasAway) {
            rope = rope();
        }
        rope.lengths(Mth.lerp(share, atTip, RodBench.THREAD) * pixel, floatBottom * pixel, underFloat * pixel);
        if (from != null) {
            // A line with a hook alone had it at its end.
            boolean hookOnly = !parts.spoon() && !parts.bobber() && parts.hook() != null;
            Vec3 tie = hookOnly ? at.lerp(from[0], atTip / (atTip + RodLayout.HOOK_DROP)) : from[0];
            rope.layOut(at, tie, parts.hook() != null && !parts.spoon() ? from[1] : null, now);
        } else {
            rope.follow(at, now);
        }
        float push = SceneMotion.takeSwing() * pixel;
        if (push > 0.0F) {
            WorldHands.head().map(head -> head.up().cross(head.forward()).scale(push)).ifPresent(way -> rope.nudge(way.x, way.y, way.z));
        }
        hang(rod, parts, share);
    }

    /** Takes over where the rope hangs, in the rod's pixels. */
    private void hang(Rod rod, RodParts parts, float share) {
        middle = rod.pixels(rope.point(1));
        Vector3f tie = rod.pixels(rope.end());
        Vector3f up = rod.pixels(rope.end().add(rope.upAtEnd())).sub(tie).normalize();
        foot = rod.pixels(rope.floatBottomPoint());
        Vector3f hook = rod.pixels(rope.hook());
        Vector3f hookUp = new Vector3f(foot).sub(hook);
        hookUp = hookUp.lengthSquared() < 1.0E-6F ? new Vector3f(up) : hookUp.normalize();
        set(Hung.FLOAT, tie, up);
        set(Hung.SPOON, tie, up);
        set(Hung.HOOK, hook, hookUp);
        set(Hung.BAIT, new Vector3f(hookUp).mul(-RodBench.BAIT_LOWER * share).add(hook), hookUp);
        // At the tip a line without a hook ends under the float.
        last = parts.hook() != null ? new Vector3f(hook) : new Vector3f(foot).lerp(hook, share);
    }

    private void set(Hung hung, Vector3f end, Vector3f up) {
        ends[hung.ordinal()] = end;
        ups[hung.ordinal()] = up;
    }

    private static LineRope rope() {
        return new LineRope(SEGMENTS, true, true);
    }

    /** A place on the blank as far on its way there from the tip as the rig is; the bend is not in it. */
    private Vector3f brought(float along, float aside, float share) {
        return new Vector3f(RodLayout.TIP).lerp(RodBench.keeper(along, aside, side), share);
    }

    private static Vector3f bent(Rod rod, Vector3f at) {
        RodBend bend = rod.bend();
        return bend == null ? at : bend.apply(at);
    }

    /** The rig is back at the tip: it hangs there on from where it is. */
    private void giveBack(RodParts parts, Player angler, InteractionHand hand) {
        boolean hooked = parts.hook() != null && !parts.spoon();
        boolean floats = parts.bobber() || parts.spoon();
        Hanging.seed(angler, hand, hooked && !floats ? rope.hook() : rope.end(), hooked && floats ? rope.hook() : null);
    }

    /** Whether the line on its way up the rod still goes through a guide that far along it. */
    boolean through(float guide) {
        return guide < along - GUIDE;
    }

    /**
     * The whole line, from the reel through the guides it still goes through ({@code blank}; on a rod without a reel from its knot) to
     * where it leaves the rod and down to its end. A float has its own stem in place of the line.
     */
    void lines(LineRibbon line, RodParts parts, List<Vector3f> blank) {
        List<Vector3f> run = new ArrayList<>(blank);
        if (run.isEmpty()) {
            run.add(new Vector3f(knot));
        }
        run.add(leaves);
        thin(line, run);
        // A band of its own: round so sharp a corner one band would narrow to a point.
        List<Vector3f> down = new ArrayList<>(List.of(leaves, middle, end(Hung.FLOAT)));
        if (!parts.spoon() && !parts.bobber()) {
            down.add(last);
        }
        thin(line, down);
        if (!parts.spoon() && parts.bobber()) {
            thin(line, List.of(foot, last));
        }
    }

    private void thin(LineRibbon line, List<Vector3f> run) {
        float[] widths = new float[run.size()];
        Arrays.fill(widths, Mth.lerp(share(), 1.0F, THIN));
        line.path(run.toArray(Vector3f[]::new), widths);
    }

    /** Where that part is tied to the line: the rod's pixels, the bend in it. */
    public Vector3f end(Hung hung) {
        Vector3f end = ends[hung.ordinal()];
        return end == null ? new Vector3f(RodLayout.TIP) : new Vector3f(end);
    }

    /** The way up along the line there. */
    public Vector3f up(Hung hung) {
        Vector3f up = ups[hung.ordinal()];
        return up == null ? new Vector3f(0.0F, 1.0F, 0.0F) : new Vector3f(up);
    }

    /** Where the line of a rod without a reel is tied now. */
    public Vector3f knot() {
        return new Vector3f(knot);
    }
}
