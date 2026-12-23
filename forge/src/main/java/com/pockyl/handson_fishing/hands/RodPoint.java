package com.pockyl.handson_fishing.hands;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * The point of a held rod its motion is judged by, from pose to pose: {@link #ALONG} metres along the rod from the palm, so that
 * a flick of the wrist moves it as an arm's swing does. It is taken relative to the head, and what the head's own turn explains
 * is no motion of the rod: walking, a teleport, a snap turn, a turn of the stick and a look round leave it still.
 */
final class RodPoint {
    /** Metres from the palm along the rod. */
    static final double ALONG = 0.6D;
    /** Metres a second no hand reaches: the tracking was lost and came back elsewhere. */
    static final double LOST_SPEED = 20.0D;
    /** Seconds between two poses: nearer ones are taken as one, after a longer gap the motion starts anew. */
    private static final double SHORTEST = 0.01D;
    private static final double LONGEST = 0.25D;
    /** After a snap turn the point moved in the turned frame by less than this share of what it moved in the room. */
    private static final double SNAP_STILL = 0.35D;

    /** The point from the head, and over the feet. */
    private Vec3 at = Vec3.ZERO;
    private double height;
    private Vec3 look = new Vec3(0.0D, 0.0D, 1.0D);
    private double lookYaw;
    private boolean known;
    private double waited;

    private double dt;
    private Vec3 velocity = Vec3.ZERO;
    private double speed;
    private double rise;
    private double snapped;
    private boolean lost;
    private double ease = 1.0D;
    private final double lostSpeed;

    RodPoint() {
        this(LOST_SPEED);
    }

    /** {@code lostSpeed}: metres a second over which the tracking is taken to have been lost. */
    RodPoint(double lostSpeed) {
        this.lostSpeed = lostSpeed;
    }

    /**
     * One pose more; true when it makes a step to judge. False for the first pose, one too soon after the last, and one the
     * tracking lost ({@link #lost()}: what was gathered from the poses before is worth nothing).
     */
    boolean tick(Vec3 palm, Vec3 rod, Vec3 head, Vec3 gaze, double seconds) {
        lost = false;
        snapped = 0.0D;
        double length = rod.length();
        if (!Turns.finite(palm) || !Turns.finite(rod) || !Turns.finite(head) || !Turns.finite(gaze) || length < 1.0E-6D
                || !(seconds >= 0.0D)) {
            reset();
            lost = true;
            return false;
        }
        waited += seconds;
        if (known && waited < SHORTEST) {
            return false;
        }
        dt = waited;
        waited = 0.0D;
        Vec3 point = palm.add(rod.scale(ALONG / length));
        Vec3 now = point.subtract(head);
        Vec3 level = Turns.level(gaze);
        // Straight up or down the look has no way of its own: the last one stands.
        Vec3 nowLook = level.length() < 0.1D ? look : level.normalize();
        double nowYaw = lookYaw + Mth.wrapDegrees(Turns.yaw(nowLook) - lookYaw);
        boolean before = known;
        Vec3 last = at;
        double lastHeight = height;
        double turned = nowYaw - lookYaw;
        at = now;
        height = point.y;
        look = nowLook;
        lookYaw = nowYaw;
        known = true;
        if (!before || dt > LONGEST) {
            lost = before;
            return false;
        }
        Vec3 room = now.subtract(last);
        Vec3 own = now.subtract(Turns.turn(last, turned));
        if (Math.abs(turned) >= Turns.SNAP && own.length() < SNAP_STILL * room.length()) {
            snapped = turned;
            room = own;
        }
        velocity = room.scale(1.0D / dt);
        speed = Math.min(room.length(), own.length()) / dt;
        double up = room.y / dt;
        double upFeet = (height - lastHeight) / dt;
        // The head ducking under a still hand raises nothing, nor does standing up with the rod.
        rise = up > 0.0D && upFeet > 0.0D ? Math.min(up, upFeet) : 0.0D;
        if (speed > lostSpeed) {
            lost = true;
            return false;
        }
        velocity = velocity.scale(ease);
        speed *= ease;
        rise *= ease;
        return true;
    }

    /** How many times faster than it is the motion counts: more for tired arms, 1 as it is. */
    void ease(double factor) {
        ease = factor;
    }

    /** {@code metres} the point has to go, for the ease set. */
    double eased(double metres) {
        return metres / ease;
    }

    void reset() {
        known = false;
        waited = 0.0D;
    }

    boolean lost() {
        return lost;
    }

    /** Seconds the last step took. */
    double dt() {
        return dt;
    }

    /** The point from the head, metres. */
    Vec3 at() {
        return at;
    }

    /** The point over the feet, metres. */
    double height() {
        return height;
    }

    /** The head's level way, unit length. */
    Vec3 look() {
        return look;
    }

    /** The head's yaw, degrees, counted on past a full turn. */
    double lookYaw() {
        return lookYaw;
    }

    /** Metres a second, seen from the head, not turning with it. */
    Vec3 velocity() {
        return velocity;
    }

    /** Metres a second the rod itself moved: the slower of its motion in the room and against the turning head. */
    double speed() {
        return speed;
    }

    /** Metres a second the point rose both over the head and over the feet. */
    double rise() {
        return rise;
    }

    /** Degrees the game snapped the player round in this step, 0 for none: what is kept from before has to be turned along. */
    double snapped() {
        return snapped;
    }
}
