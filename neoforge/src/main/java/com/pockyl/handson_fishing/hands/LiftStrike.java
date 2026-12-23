package com.pockyl.handson_fishing.hands;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;
import java.util.Locale;

/**
 * Tells a strike: the rod lifted, or jerked aside or back, quickly and some way within the last third of a second, from any pose
 * and out of any motion. No rest is asked for before: a hand that waits for a bite is never quite still. An angler may breathe,
 * tremble, walk, turn the crank, lower the rod and raise it slowly without striking. One motion strikes once: the next strike comes
 * when the rod has slowed down in between.
 *
 * <p>Fed as {@link SwingCast} is, while a rod is in the hand: metres from the player's feet, world axes. The head ducking under a
 * still hand, standing up with the rod, a snap turn and turning round with the rod are no strikes. The server heeds a strike only
 * when something is at the hook, or comes to it a moment later.
 */
public final class LiftStrike {
    /** Metres a second the point must rise at, and metres it rose within {@link #WINDOW}: a short lift of the wrist makes 1.5 and 0.2. */
    public static final double LIFT_SPEED = 0.9D;
    public static final double LIFT = 0.1D;
    /** The same for a jerk aside or back: more, as laying the rod over against a running fish is slower. */
    public static final double SWEEP_SPEED = 2.2D;
    public static final double SWEEP = 0.25D;
    /** Seconds a strike's way is looked for in, and seconds its speed is read over. */
    public static final double WINDOW = 0.3D;
    private static final double READ = 0.07D;
    /** A jerk goes aside or back, never ahead (within 60 degrees of the look), and falls no more than this share of its speed. */
    private static final double SWEEP_AHEAD = 0.5D;
    private static final double SWEEP_FALL = 0.5D;
    /** The look turned this far (degrees) within the window: the angler turns round, and the rod with them. */
    private static final double TURNS_ROUND = 25.0D;
    /** The rod has slowed down when it goes at under this share of what strikes. */
    private static final double SLOWED = 0.5D;

    /** Where the judged point was: from the head, and over the feet. */
    private record Sample(double time, Vec3 at, double height, double lookYaw) {
        Sample turned(double degrees) {
            return new Sample(time, Turns.turn(at, degrees), height, lookYaw + degrees);
        }
    }

    private final RodPoint point = new RodPoint();
    private final Deque<Sample> samples = new ArrayDeque<>();
    private double time;
    private double ease = 1.0D;
    private boolean spent;
    /** The best there was since {@link #watch}: metres a second and metres up, then aside. */
    private double liftSpeed;
    private double liftWay;
    private double sweepSpeed;
    private double sweepWay;

    /** The pose of this frame, as in {@link SwingCast#tick}; true on the one the rod strikes. */
    public boolean tick(Vec3 palm, Vec3 rod, Vec3 head, Vec3 look, double seconds) {
        boolean step = point.tick(palm, rod, head, look, seconds);
        if (point.lost()) {
            samples.clear();
        }
        if (Double.isFinite(seconds) && seconds > 0.0D) {
            time += seconds;
        }
        if (point.snapped() != 0.0D) {
            int count = samples.size();
            for (int i = 0; i < count; i++) {
                samples.add(samples.remove().turned(point.snapped()));
            }
        }
        if (!step) {
            return false;
        }
        Sample now = new Sample(time, point.at(), point.height(), point.lookYaw());
        while (!samples.isEmpty() && time - samples.peek().time > WINDOW + 1.0E-6D) {
            samples.remove();
        }
        Sample before = null;
        for (Iterator<Sample> latest = samples.descendingIterator(); before == null && latest.hasNext(); ) {
            Sample sample = latest.next();
            before = time - sample.time >= READ - 1.0E-6D ? sample : null;
        }
        boolean strikes = before != null && judge(now, before);
        samples.add(now);
        return strikes;
    }

    private boolean judge(Sample now, Sample before) {
        double dt = now.time - before.time;
        Vec3 own = way(before, now);
        double rise = rise(before, now) * ease / dt;
        double speed = own.length() * ease / dt;
        double lifted = 0.0D;
        double swept = 0.0D;
        double looked = 0.0D;
        for (Sample from : samples) {
            lifted = Math.max(lifted, rise(from, now) * ease);
            swept = Math.max(swept, Turns.level(way(from, now)).length() * ease);
            looked = Math.max(looked, Math.abs(now.lookYaw - from.lookYaw));
        }
        Vec3 level = Turns.level(own);
        boolean aside = looked < TURNS_ROUND && level.dot(point.look()) <= SWEEP_AHEAD * level.length()
                && own.y >= -SWEEP_FALL * own.length();
        liftSpeed = Math.max(liftSpeed, rise);
        liftWay = Math.max(liftWay, lifted);
        if (aside) {
            sweepSpeed = Math.max(sweepSpeed, speed);
            sweepWay = Math.max(sweepWay, swept);
        }
        if (spent) {
            spent = rise >= SLOWED * LIFT_SPEED || speed >= SLOWED * SWEEP_SPEED;
            return false;
        }
        spent = rise >= LIFT_SPEED && lifted >= LIFT || aside && speed >= SWEEP_SPEED && swept >= SWEEP;
        return spent;
    }

    /** The way the rod itself went: the shorter of its way in the room and as the turning head sees it. */
    private static Vec3 way(Sample from, Sample to) {
        Vec3 room = to.at.subtract(from.at);
        Vec3 turned = to.at.subtract(Turns.turn(from.at, Mth.wrapDegrees(to.lookYaw - from.lookYaw)));
        return turned.lengthSqr() < room.lengthSqr() ? turned : room;
    }

    /** Metres up both from the head and over the feet: ducking under a still hand raises nothing, nor does standing up with the rod. */
    private static double rise(Sample from, Sample to) {
        return Math.max(0.0D, Math.min(to.at.y - from.at.y, to.height - from.height));
    }

    /** How many times harder than it is every lift counts: above 1 for tired arms. */
    public void ease(double factor) {
        ease = factor;
    }

    /** From now on {@link #best} is told anew. */
    public void watch() {
        liftSpeed = 0.0D;
        liftWay = 0.0D;
        sweepSpeed = 0.0D;
        sweepWay = 0.0D;
    }

    /** The best motion since {@link #watch}, against what strikes: for the log. */
    public String best() {
        return String.format(Locale.ROOT, "up %.2f m/s and %.2f m (strikes from %.2f and %.2f), aside or back %.2f and %.2f (%.2f and %.2f)",
                liftSpeed, liftWay, LIFT_SPEED, LIFT, sweepSpeed, sweepWay, SWEEP_SPEED, SWEEP);
    }

    public void reset() {
        point.reset();
        samples.clear();
        spent = false;
    }
}
