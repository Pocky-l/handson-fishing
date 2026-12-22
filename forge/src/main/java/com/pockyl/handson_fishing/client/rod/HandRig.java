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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * What hangs from the line of a rod in a tracked hand (VR) while the rod is built there. The tip is a metre from the hand, so the line
 * runs back from it along the blank and the float, the hook and the bait (or the spoon) hang ahead of the reel, each on a thread
 * of its own, to be taken one by one. They come there as the building begins and go back to the tip as it ends, swinging:
 * {@link #share} is how far on the way they are. Where nothing hangs yet the thread swings all the same, for the see-through part.
 */
public final class HandRig {
    /** Seconds the rig takes to the hand and back. */
    private static final float TIME = 0.45F;
    private static final int SEGMENTS = 2;
    /** How wide the line is where the rig hangs, of its own width: a whole pixel is four centimetres here and hid the parts behind it. */
    private static final float THIN = 0.5F;
    /** Seconds the side of the blank the threads leave it on takes to follow the wrist. */
    private static final double SIDE_EVEN = 0.12D;

    private final LineRope[] ropes = new LineRope[Hung.values().length];
    private final Vector3f[] keepers = new Vector3f[ropes.length];
    private final Vector3f[] bends = new Vector3f[ropes.length];
    private final Vector3f[] ends = new Vector3f[ropes.length];
    private final Vector3f[] ups = new Vector3f[ropes.length];
    private final Vector3f side = new Vector3f(-1.0F, 0.0F, 0.0F);
    private Vector3f knot = new Vector3f();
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
        open = Mth.clamp(open + (float) (building ? dt : -dt) / TIME, 0.0F, 1.0F);
        long now = System.nanoTime();
        if (away()) {
            if (!wasAway) {
                giveBack(rod, parts, angler, hand);
            }
            return;
        }
        Vector3f down = rod.pixels(tip.add(0.0D, -1.0D, 0.0D)).sub(rod.pixels(tip)).normalize();
        Vector3f low = RodBench.side(down);
        side.lerp(low, wasAway ? 1.0F : (float) (1.0D - Math.exp(-dt / SIDE_EVEN)));
        if (side.lengthSquared() < 1.0E-4F) {
            side.set(low);
        }
        side.normalize();
        Vec3[] from = wasAway ? Hanging.ends(angler, hand) : null;
        float pixel = rod.pixel() / 16.0F;
        float share = share();
        float push = SceneMotion.takeSwing() * pixel;
        Vec3 aside = push <= 0.0F ? Vec3.ZERO
                : WorldHands.head().map(head -> head.up().cross(head.forward()).scale(push)).orElse(Vec3.ZERO);
        for (Hung hung : Hung.values()) {
            int i = hung.ordinal();
            keepers[i] = brought(rod, hung.along(), share);
            Vec3 at = rod.world(keepers[i]);
            if (wasAway) {
                ropes[i] = new LineRope(SEGMENTS, hung == Hung.FLOAT || hung == Hung.SPOON, true);
            }
            LineRope rope = ropes[i];
            rope.lengths(Mth.lerp(share, atTip(parts, hung), RodBench.THREAD) * pixel, 0.0D, 0.0D);
            if (from != null) {
                rope.layOut(at, parts.bobber() && hung != Hung.FLOAT && !parts.spoon() ? from[1] : from[0], null, now);
            } else {
                rope.follow(at, now);
            }
            if (push > 0.0F) {
                rope.nudge(aside.x, aside.y, aside.z);
            }
            bends[i] = rod.pixels(rope.point(1));
            ends[i] = rod.pixels(rope.end());
            Vec3 end = rope.end();
            ups[i] = rod.pixels(end.add(rope.upAtEnd())).sub(ends[i]).normalize();
        }
        knot = brought(rod, RodBench.KNOT, share);
    }

    /** A place on the blank as far on its way there from the tip as the rig is. */
    private Vector3f brought(Rod rod, float along, float share) {
        Vector3f at = new Vector3f(RodLayout.TIP).lerp(RodBench.keeper(along, side), share);
        RodBend bend = rod.bend();
        return bend == null ? at : bend.apply(at);
    }

    /** How far under the tip a part hangs when the rig is away, in the rod's pixels. */
    private static float atTip(RodParts parts, Hung hung) {
        return hung == Hung.FLOAT || hung == Hung.SPOON || hung == Hung.END ? Hanging.drop(parts, true)
                : Hanging.drop(parts, true) + (parts.bobber() ? Hanging.floatBottom(parts) + RodLayout.HOOK_DROP : 0.0F);
    }

    /** The rig is back at the tip: it hangs there on from where it is. */
    private void giveBack(Rod rod, RodParts parts, Player angler, InteractionHand hand) {
        Hung main = parts.spoon() ? Hung.SPOON : parts.bobber() ? Hung.FLOAT : parts.hook() != null ? Hung.HOOK : Hung.END;
        LineRope end = ropes[main.ordinal()];
        LineRope hook = ropes[Hung.HOOK.ordinal()];
        if (end != null) {
            Hanging.seed(angler, hand, end.end(), main == Hung.FLOAT && parts.hook() != null ? hook.end() : null);
        }
        Arrays.fill(ropes, null);
    }

    /** What hangs on this line, from the tip down to the hand. */
    private static List<Hung> on(RodParts parts) {
        List<Hung> on = new ArrayList<>(3);
        if (!parts.line()) {
            return on;
        }
        if (parts.spoon()) {
            on.add(Hung.SPOON);
            return on;
        }
        if (parts.bobber()) {
            on.add(Hung.FLOAT);
        }
        if (parts.hook() != null) {
            on.add(Hung.HOOK);
            if (parts.bait() != null) {
                on.add(Hung.BAIT);
            }
        }
        if (on.isEmpty()) {
            on.add(Hung.END);
        }
        return on;
    }

    /** The threads, and the line that brings them from the tip; on a rod without a reel it is tied on the free reel seat. */
    void lines(LineRibbon line, RodParts parts, Vector3f tip) {
        List<Hung> on = on(parts);
        List<Vector3f> run = new ArrayList<>(on.size() + 2);
        run.add(new Vector3f(tip));
        for (Hung hung : on) {
            run.add(keepers[hung.ordinal()]);
        }
        if (parts.reel() == null) {
            run.add(knot);
        }
        float thin = Mth.lerp(share(), 1.0F, THIN);
        float[] widths = new float[run.size()];
        Arrays.fill(widths, thin);
        widths[0] = 1.0F;
        line.path(run.toArray(Vector3f[]::new), widths);
        for (Hung hung : on) {
            int i = hung.ordinal();
            line.path(new Vector3f[] {keepers[i], bends[i], ends[i]}, new float[] {thin, thin, thin});
        }
    }

    /** Where the thread of a part ends, the part's own tie: the rod's pixels, the bend in it. */
    public Vector3f end(Hung hung) {
        Vector3f end = ends[hung.ordinal()];
        return end == null ? new Vector3f(RodLayout.TIP) : new Vector3f(end);
    }

    /** The way up along that thread at its end. */
    public Vector3f up(Hung hung) {
        Vector3f up = ups[hung.ordinal()];
        return up == null ? new Vector3f(0.0F, 1.0F, 0.0F) : new Vector3f(up);
    }

    /** Where the line of a rod without a reel is tied now. */
    public Vector3f knot() {
        return new Vector3f(knot);
    }
}
