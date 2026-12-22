package com.pockyl.handson_fishing.hands;

import net.minecraft.world.phys.Vec3;

/**
 * Tells a strike: the rod lifted, or swept aside, quickly and far enough from where it lay. It lies where its point was on a slow
 * average, so an angler may hold the rod at any height, breathe, tremble, lower it and raise it slowly without striking. After
 * a strike the rod has to come to rest again before the next.
 *
 * <p>Fed as {@link SwingCast} is, while a line is out: metres from the player's feet, world axes, once a tick. The head ducking
 * under a still hand, standing up with the rod, a snap turn and turning round with the rod are no strikes. The server heeds
 * a strike only when something is at the hook.
 */
public final class LiftStrike {
    /** Metres a second the point must rise at, and metres over its slow mean: a short lift of the wrist makes 1.5 and 0.2. */
    public static final double LIFT_SPEED = 0.9D;
    public static final double LIFT = 0.12D;
    /** The same for a sweep aside: only one clearly meant, as laying the rod over against a running fish is slower. */
    public static final double SWEEP_SPEED = 2.2D;
    public static final double SWEEP = 0.3D;
    /** A sweep goes aside or back, never ahead (within 60 degrees of the look), and falls no more than this share of its speed. */
    private static final double SWEEP_AHEAD = 0.5D;
    private static final double SWEEP_FALL = 0.5D;
    /** The look this far (degrees) off its own slow mean: the angler turns round, and the rod with them. */
    private static final double TURNS_ROUND = 25.0D;
    /** Seconds the slow mean runs over. */
    public static final double MEAN = 0.5D;
    /** The rod is at rest when its point has moved slower than this, trembling evened out, for so many seconds. */
    public static final double REST_SPEED = 0.4D;
    public static final double REST = 0.2D;
    private static final double EVENED = 0.12D;

    private final RodPoint point = new RodPoint();
    private boolean known;
    private Vec3 mean = Vec3.ZERO;
    private double meanHeight;
    private double meanLook;
    private Vec3 drift = Vec3.ZERO;
    private double rested;
    private boolean armed;

    /** The pose of this tick, as in {@link SwingCast#tick}; true on the tick the rod strikes. */
    public boolean tick(Vec3 palm, Vec3 rod, Vec3 head, Vec3 look, double seconds) {
        boolean step = point.tick(palm, rod, head, look, seconds);
        if (point.lost()) {
            known = false;
            armed = false;
        }
        if (!step) {
            return false;
        }
        double dt = point.dt();
        if (!known) {
            known = true;
            meanLook = point.lookYaw();
            settle();
            drift = Vec3.ZERO;
            rested = 0.0D;
        }
        if (point.snapped() != 0.0D) {
            mean = Turns.turn(mean, point.snapped());
            meanLook += point.snapped();
        }
        // Moving with the turning head is lying still. Rest is judged by the true speed, whatever the ease.
        double own = point.velocity().length() < 1.0E-6D ? 0.0D : point.speed() / point.velocity().length();
        drift = drift.lerp(point.velocity().scale(point.eased(own)), Turns.share(dt, EVENED));
        rested = drift.length() < REST_SPEED ? rested + dt : 0.0D;
        if (!armed && rested >= REST) {
            armed = true;
            settle();
        }
        boolean strikes = armed && (lifted() || swept());
        double share = Turns.share(dt, MEAN);
        mean = mean.lerp(point.at(), share);
        meanHeight += (point.height() - meanHeight) * share;
        meanLook += (point.lookYaw() - meanLook) * share;
        if (strikes) {
            armed = false;
            rested = 0.0D;
        }
        return strikes;
    }

    /** How many times harder than it is every lift counts: above 1 for tired arms. */
    public void ease(double factor) {
        point.ease(factor);
    }

    public void reset() {
        point.reset();
        known = false;
        armed = false;
    }

    private void settle() {
        mean = point.at();
        meanHeight = point.height();
    }

    private boolean lifted() {
        return point.rise() >= LIFT_SPEED && point.at().y - mean.y >= point.eased(LIFT)
                && point.height() - meanHeight >= point.eased(LIFT);
    }

    private boolean swept() {
        Vec3 way = Turns.level(point.velocity());
        return Math.abs(point.lookYaw() - meanLook) < TURNS_ROUND && point.speed() >= SWEEP_SPEED
                && Turns.level(point.at().subtract(mean)).length() >= point.eased(SWEEP)
                && way.dot(point.look()) <= SWEEP_AHEAD * way.length()
                && point.velocity().y >= -SWEEP_FALL * point.velocity().length();
    }
}
