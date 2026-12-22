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
 * drawn fist ending at the palm and reaching back along +Z. The rod runs the way the hand points, raised a little; the reel hangs
 * under it and the crank stands out to the free hand's side: the models have it on -X, which is left of a rod in the right hand,
 * so a rod in the left hand is mirrored whole. No client class: the game tests read it on a server.
 */
public final class RodGrip {
    /** The pixel of the handle the fist closes round: right behind the reel's foot (9 to 11). */
    public static final float GRIP_Y = 6.7F;
    /** Blocks from the palm (the fist's front end) back into the fist where the handle runs: the fist's middle. */
    public static final float IN_FIST = 0.05F;
    /** The rod's axis, and the crank's axle, in the rod's pixels: the axle runs along X. */
    public static final float AXIS = 8.0F;
    public static final float AXLE_Y = 10.0F;
    public static final float AXLE_Z = 4.0F;
    /** Degrees over the level from which a raised pole pulls at all, and in full. */
    public static final double PULLS_FROM = 15.0D;
    public static final double PULLS_FULL = 45.0D;
    private static final float PIXEL = 1.0F / 16.0F;

    private RodGrip() {
    }

    /**
     * From the rod's model pixels to the palm's frame.
     *
     * @param left  whether the rod is in the left hand: mirrored, so the determinant is negative and faces wind the other way
     * @param angle degrees the rod is raised over the way the hand points
     * @param size  the model's scale, 1 for a pixel of a sixteenth of a block
     */
    public static Matrix4f matrix(boolean left, float angle, float size) {
        float scale = size * PIXEL;
        return new Matrix4f().translation(0.0F, 0.0F, IN_FIST)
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

    /** The knob in the rod's pixels with the crank turned {@code degrees}. */
    public static Vector3f knobAt(Vector3fc knob, double degrees) {
        double at = (degrees + restDegrees(knob)) * Mth.DEG_TO_RAD;
        double radius = Math.hypot(knob.y() - AXLE_Y, knob.z() - AXLE_Z);
        return new Vector3f(knob.x(), (float) (AXLE_Y + radius * Math.cos(at)), (float) (AXLE_Z + radius * Math.sin(at)));
    }

    /**
     * How hard a pole held this way pulls at its fish, against a held use button: a pole has no reel, raising it is what brings the
     * fish in. Nothing until it stands {@link #PULLS_FROM} degrees over the level, all of it from {@link #PULLS_FULL}.
     */
    public static float polePull(Vec3 rod) {
        double length = rod.length();
        if (!(length > 1.0E-6D)) {
            return 0.0F;
        }
        double raised = Math.asin(Mth.clamp(rod.y / length, -1.0D, 1.0D)) * Mth.RAD_TO_DEG;
        return (float) Mth.clamp((raised - PULLS_FROM) / (PULLS_FULL - PULLS_FROM), 0.0D, 1.0D);
    }

    private static double restDegrees(Vector3fc knob) {
        return Math.atan2(knob.z() - AXLE_Z, knob.y() - AXLE_Y) * Mth.RAD_TO_DEG;
    }
}
