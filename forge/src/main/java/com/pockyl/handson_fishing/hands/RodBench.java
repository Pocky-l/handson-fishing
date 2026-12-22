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

/**
 * A rod being built while it lies in a tracked hand (VR): how its scene lies on that hand, where along the blank what hangs from the
 * line is brought near, and which part the free hand is at. In the rod's model pixels, where the free hand's side is always -X (a rod
 * in the left hand is mirrored whole). No client class: the game tests read it on a server.
 */
public final class RodBench {
    /** How the scene ({@code diegesis/scenes/rod.json}) has the rod: where {@code rod_frame} is, how it leans, its size there. */
    public static final Vector3fc FRAME_AT = new Vector3f(8.0F, 8.0F, 8.0F);
    public static final Vector3fc FRAME_TURN = new Vector3f(0.0F, 0.0F, -60.0F);
    public static final float FRAME_SCALE = 0.42F;
    /** The model's pixel the {@code rod} node lies at. */
    public static final Vector3fc ANCHOR = new Vector3f(8.0F, 13.5F, 8.0F);

    /** Pixels of thread from the blank to what hangs there. */
    public static final float THREAD = 3.0F;
    /** Pixels from the rod's axis to where the threads leave it: a hanging float clears the blank of an upright rod. */
    public static final float ASIDE = 2.8F;
    /** How much the free hand's side counts against the lower one when the threads' side of the blank is chosen. */
    private static final float FREE_SIDE = 1.0F;
    private static final float LOW_SIDE = 1.3F;
    /** The blank from the butt to the tip. */
    private static final float BUTT = -1.0F;
    /** Metres within which a hand shut at the blank or the reel is at the rod, and how far along the rod (pixels) that goes. */
    private static final float AT_ROD = 0.12F;
    private static final float AT_REEL = 0.2F;
    private static final float AT_FROM = -3.5F;
    private static final float AT_TO = 24.0F;

    /** What the line carries, each brought to its own place on the blank ahead of the reel, about twelve centimetres apart. */
    public enum Hung {
        FLOAT(22.8F),
        HOOK(19.0F),
        BAIT(16.0F),
        SPOON(19.0F),
        /** The bare end of a line that carries nothing. */
        END(19.0F);

        private final float along;

        Hung(float along) {
            this.along = along;
        }

        /** How far up the rod its thread is tied. */
        public float along() {
            return along;
        }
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
     * The side of the blank the threads leave it on, unit length across the rod (x and z): the free hand's, turned to the lower one so
     * that what hangs there does not hang through the blank.
     *
     * @param down the world's down in the rod's frame, unit length
     */
    public static Vector3f side(Vector3fc down) {
        Vector3f side = new Vector3f(down.x() * LOW_SIDE - FREE_SIDE, 0.0F, down.z() * LOW_SIDE);
        return side.lengthSquared() < 1.0E-4F ? new Vector3f(0.0F, 0.0F, -1.0F) : side.normalize();
    }

    /** The point {@code along} the rod where a thread leaves it on that {@link #side}. */
    public static Vector3f keeper(float along, Vector3fc side) {
        return new Vector3f(RodGrip.AXIS + side.x() * ASIDE, along, RodGrip.AXIS + side.z() * ASIDE);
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
        return at.distance(RodGrip.AXIS, Mth.clamp(at.y(), BUTT, RodLayout.TIP[1]), RodGrip.AXIS);
    }

    /**
     * Whether a hand is at the rod itself, to take it up for building or to be done with it: by the handle, the reel or the blank as
     * far as the parts hang.
     *
     * @param metre how many pixels of the rod a metre of the player is
     */
    public static boolean atRod(Vector3fc palm, boolean reel, float metre) {
        if (reel && palm.distance(RodGrip.AXIS, RodGrip.AXLE_Y, RodGrip.AXLE_Z) <= AT_REEL * metre) {
            return true;
        }
        return palm.y() >= AT_FROM && palm.y() <= AT_TO && fromBlank(palm) <= AT_ROD * metre;
    }
}
