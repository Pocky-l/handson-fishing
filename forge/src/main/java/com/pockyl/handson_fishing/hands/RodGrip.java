package com.pockyl.handson_fishing.hands;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Quaternionfc;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * How a rod lies in a tracked hand (VR): one matrix from the rod's model pixels to the palm, for either hand. The drawing of the rod,
 * its tip, the crank's place and whatever else has to meet the rod in the hand all take it from here, so they agree in both eyes.
 *
 * <p>The palm's frame is the library's ({@code HandLook}): blocks to the player, the hand pointing along -Z, its back up (+Y), the
 * drawn fist ending at the palm and reaching back along +Z. That palm is the controller's pointing tip, so the real fist is behind and
 * under it ({@link #HOLD}). The rod runs the way the hand points, raised a little, as a thumb laid along it; the reel hangs
 * under it and the crank stands out to the free hand's side: the models have it on -X, which is left of a rod in the right hand,
 * so a rod in the left hand is mirrored whole. No client class: the game tests read it on a server.
 */
public final class RodGrip {
    /** The pixel of the handle the fist closes round: right behind the reel's foot (9 to 11). */
    public static final float GRIP_Y = 6.7F;
    /**
     * Where the middle of the fist is from the palm, metres: to the free hand's side, down, back. A Touch controller's grip (the
     * pose of the hand round it) is 7.6 cm behind its tip and 2.8 cm under it.
     */
    public static final Vector3fc HOLD = new Vector3f(0.0F, 0.028F, 0.075F);
    /** The rod's axis, and the crank's axle, in the rod's pixels: the axle runs along X. */
    public static final float AXIS = 8.0F;
    public static final float AXLE_Y = 10.0F;
    public static final float AXLE_Z = 4.0F;
    /** Degrees over the level from which a raised pole pulls at all, and in full: a level hand holds it at about 30. */
    public static final double PULLS_FROM = 25.0D;
    public static final double PULLS_FULL = 55.0D;
    /** Degrees from which a pole held up takes its empty line out of the water. */
    public static final double TAKES_IN = 70.0D;
    private static final float PIXEL = 1.0F / 16.0F;

    private RodGrip() {
    }

    /** From the rod's model pixels to the palm's frame, the fist where {@link #HOLD} has it. */
    public static Matrix4f matrix(boolean left, float angle, float size) {
        return matrix(left, angle, size, HOLD);
    }

    /**
     * From the rod's model pixels to the palm's frame.
     *
     * @param left  whether the rod is in the left hand: mirrored, so the determinant is negative and faces wind the other way
     * @param angle degrees the rod is raised over the way the hand points
     * @param size  the model's scale, 1 for a pixel of a sixteenth of a block
     * @param hold  where the fist's middle is, as {@link #HOLD}
     */
    public static Matrix4f matrix(boolean left, float angle, float size, Vector3fc hold) {
        float scale = size * PIXEL;
        return new Matrix4f().translation(left ? hold.x() : -hold.x(), -hold.y(), hold.z())
                .rotateX((angle - 90.0F) * Mth.DEG_TO_RAD)
                .scale(left ? -scale : scale, scale, scale)
                .translate(-AXIS, -GRIP_Y, -AXIS);
    }

    /** The way the straight rod points in the world for a hand turned by {@code hand}, unit length. */
    public static Vec3 way(Quaternionfc hand, float angle) {
        float raised = angle * Mth.DEG_TO_RAD;
        return new Vec3(new Quaternionf(hand).transform(new Vector3f(0.0F, Mth.sin(raised), -Mth.cos(raised))));
    }

    /**
     * Degrees the crank is turned about its axle (+Y toward +Z) when its knob, at {@code knob} on the model (pixels), stands at
     * {@code angle} (radians, as {@link CrankTurn} counts the hand's).
     */
    public static double crankDegrees(double angle, Vector3fc knob) {
        return angle * Mth.RAD_TO_DEG - restDegrees(knob);
    }

    /**
     * How hard a pole held this way pulls at its fish, against a held use button: a pole has no reel, raising it is what brings the
     * fish in. Nothing until it stands {@link #PULLS_FROM} degrees over the level, all of it from {@link #PULLS_FULL}.
     */
    public static float polePull(Vec3 rod) {
        return (float) Mth.clamp((raised(rod) - PULLS_FROM) / (PULLS_FULL - PULLS_FROM), 0.0D, 1.0D);
    }

    /** Degrees a rod pointing along {@code rod} stands over the level, the least of all for no way. */
    public static double raised(Vec3 rod) {
        double length = rod.length();
        return length > 1.0E-6D ? Math.asin(Mth.clamp(rod.y / length, -1.0D, 1.0D)) * Mth.RAD_TO_DEG : -90.0D;
    }

    private static double restDegrees(Vector3fc knob) {
        return Math.atan2(knob.z() - AXLE_Z, knob.y() - AXLE_Y) * Mth.RAD_TO_DEG;
    }
}
