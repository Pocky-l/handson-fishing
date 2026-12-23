package com.pockyl.handson_fishing.hands;

import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import com.pockyl.diegesis.api.scene.OnHand;
import com.pockyl.diegesis.api.scene.Transform;
import com.pockyl.handson_fishing.look.RodLayout;
import com.pockyl.handson_fishing.station.RodStation;
import com.pockyl.handson_fishing.port.Clamp;

/**
 * A rod being built while it lies in a tracked hand (VR): how its scene lies on that hand, where the line leaves the blank and
 * what hangs from it there, and which part the free hand is at. In the rod's model pixels, where the free hand's side is always -X (a rod
 * in the left hand is mirrored whole). No client class: the game tests read it on a server.
 */
public final class RodBench {
    /** How the scene ({@code diegesis/scenes/rod.json}) has the rod: where {@code rod_frame} is, how it leans, its size there. */
    public static final Vector3fc FRAME_AT = new Vector3f(8.0F, 8.0F, 8.0F);
    public static final Vector3fc FRAME_TURN = new Vector3f(0.0F, 0.0F, -60.0F);
    public static final float FRAME_SCALE = 0.42F;
    /** The model's pixel the {@code rod} node lies at. */
    public static final Vector3fc ANCHOR = new Vector3f(8.0F, 13.5F, 8.0F);

    /** Pixels of line from the blank to the float's tie, or the spoon's. */
    public static final float THREAD = 3.0F;
    /** Pixels from the float's tie to the hook's, with or without a float; under a tall float at least so much line shows. */
    private static final float TO_HOOK = 5.5F;
    private static final float UNDER_FLOAT = 1.5F;
    /** How much lower than at the tip the bait sits on the hook: at the foot of its bend, where a hand tells the two apart. */
    public static final float BAIT_LOWER = 1.5F;
    /** Pixels from the rod's axis to where the line leaves it: the guide's; on an upright rod a hanging float has to clear the blank. */
    private static final float ASIDE = 1.9F;
    private static final float ASIDE_UPRIGHT = 3.3F;
    /** Pixels from the axis to the knot of a line without a reel: right at the blank. */
    public static final float KNOT_ASIDE = 1.3F;
    /** Where along the rod the line leaves it: at the guide ahead of the reel; from a rod raised far, nearer and nearer the tip. */
    private static final float LEAVES = 20.5F;
    private static final float LEAVES_UPRIGHT = 28.0F;
    /** Between these (the sine of how far the rod is raised) it goes from the one to the other. */
    private static final float RAISED = 0.55F;
    private static final float RAISED_FAR = 0.95F;
    /**
     * How much the free hand's side counts against the lower one when the line's side of the blank is chosen: enough
     * that the bait shows beside the reel; less on an upright rod, where the line would hang through the leaning blank.
     */
    private static final float FREE_SIDE = 0.55F;
    private static final float FREE_SIDE_UPRIGHT = 0.2F;
    private static final float LOW_SIDE = 1.3F;
    /** Off an upright rod the line keeps a little away from the reel's side; more of it would hang the line through a leaning blank. */
    private static final float UPRIGHT_BACK = 0.1F;
    /** The blank from the butt to the tip. */
    private static final float BUTT = -1.0F;
    /** What the line carries: the float on it, the hook at its end and the bait on the hook, or the spoon in their place. */
    public enum Hung {
        FLOAT, HOOK, BAIT, SPOON
    }

    /** Where the line of a rod without a reel is tied while it is built: on the free reel seat, not at the tip a metre away. */
    public static final float KNOT = 12.5F;

    private RodBench() {
    }

    /**
     * From the rod's model pixels to the scene's while it lies on a hand: there a pixel of the scene is one of the rod.
     *
     * @param left whether the rod is in the left hand: mirrored about its own length, as {@link RodGrip#matrix} has it
     */
    public static Matrix4f rodInScene(boolean left) {
        Matrix4f rod = new Matrix4f().translation(FRAME_AT)
                .rotate(Transform.toQuaternion(FRAME_TURN, new Quaternionf()))
                .rotate(Transform.toQuaternion(new Vector3f(0.0F, RodStation.START_TURN, 0.0F), new Quaternionf()));
        if (left) {
            rod.scale(-1.0F, 1.0F, 1.0F);
        }
        return rod.translate(-ANCHOR.x(), -ANCHOR.y(), -ANCHOR.z());
    }

    /** How the scene lies on the hand so that its rod is where {@link RodGrip#matrix} has the one the hand held. */
    public static OnHand onHand(float angle, float size) {
        return onHand(angle, size, RodGrip.HOLD);
    }

    /** The same with the fist at {@code hold}, as {@link RodGrip#HOLD}. */
    public static OnHand onHand(float angle, float size, Vector3fc hold) {
        Matrix4f scene = RodGrip.matrix(false, angle, size, hold).mul(rodInScene(false).invert());
        Quaternionf turn = scene.getUnnormalizedRotation(new Quaternionf());
        return new OnHand(scene.invert().transformPosition(new Vector3f()), turn, size, 0.0F);
    }

    /**
     * The side of the blank the line leaves it on, unit length across the rod (x and z): the lower one, so that what hangs there does
     * not hang through the blank, a little toward the free hand; on an upright rod the free hand's, away from the reel.
     *
     * @param down the world's down in the rod's frame, unit length
     */
    public static Vector3f side(Vector3fc down) {
        float free = Mth.lerp(raised(down), FREE_SIDE, FREE_SIDE_UPRIGHT);
        Vector3f side = new Vector3f(down.x() * LOW_SIDE - free, 0.0F, down.z() * LOW_SIDE + upright(down) * UPRIGHT_BACK);
        return side.lengthSquared() < 1.0E-4F ? new Vector3f(-1.0F, 0.0F, 0.0F) : side.normalize();
    }

    /** How far up the rod its line leaves it: what hangs there stays ahead of the reel however the rod is raised. */
    public static float leaves(Vector3fc down) {
        return Mth.lerp(raised(down), LEAVES, LEAVES_UPRIGHT);
    }

    /** How far from the rod's axis its line leaves it. */
    public static float aside(Vector3fc down) {
        return Mth.lerp(raised(down), ASIDE, ASIDE_UPRIGHT);
    }

    private static float raised(Vector3fc down) {
        float share = Clamp.clamp((upright(down) - RAISED) / (RAISED_FAR - RAISED), 0.0F, 1.0F);
        return share * share * (3.0F - 2.0F * share);
    }

    /** 0 for a rod held level or pointing down, 1 for one straight up. */
    private static float upright(Vector3fc down) {
        return Clamp.clamp(-down.y(), 0.0F, 1.0F);
    }

    /** The point {@code along} the rod and {@code aside} from its axis on that {@link #side}. */
    public static Vector3f keeper(float along, float aside, Vector3fc side) {
        return new Vector3f(RodGrip.AXIS + side.x() * aside, along, RodGrip.AXIS + side.z() * aside);
    }

    /** Pixels from the float's tie to the hook's; {@code floatBottom}: how far under its tie the float ends, 0 without one. */
    public static float toHook(float floatBottom) {
        return Math.max(TO_HOOK, floatBottom + UNDER_FLOAT);
    }

    /**
     * Which of the parts the palm is at: the nearest by its edge.
     *
     * @param places the middle of each, null for one not there for the hand now
     * @param radii  how big each is
     * @param reach  how far beyond its edge a part is still reached
     * @return its index, -1 for none
     */
    public static int nearest(Vector3fc palm, @Nullable Vector3fc[] places, float[] radii, float reach) {
        int best = -1;
        float nearest = reach;
        for (int i = 0; i < places.length; i++) {
            if (places[i] == null) {
                continue;
            }
            float off = Math.max(0.0F, palm.distance(places[i]) - radii[i]);
            if (off < nearest || off == nearest && best >= 0 && palm.distance(places[i]) < palm.distance(places[best])) {
                best = i;
                nearest = off;
            }
        }
        return best;
    }

    /** Pixels from a point to the blank. */
    public static float fromBlank(Vector3fc at) {
        return at.distance(RodGrip.AXIS, Clamp.clamp(at.y(), BUTT, RodLayout.TIP[1]), RodGrip.AXIS);
    }
}
