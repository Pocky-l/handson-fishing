package com.pockyl.handson_fishing.hands;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.pockyl.handson_fishing.port.Clamp;

/**
 * Tells a cast from the way the hand moves the rod: the trigger held, the rod swung, the finger opened. Whoever does that wants to
 * cast, so only a finger opened with the hand still, or going back or down, casts nothing: no drawing back is asked for, no arc, no
 * pose to start from, no least strength. The line flies the level way the rod's tip was moving as the finger opened, the further the
 * faster the rod went about then ({@link #power}). The moment counts a little, the speed decides.
 *
 * <p>Fed once a <em>frame</em>, line out or in, with the finger as it is in that frame: a rod turns thirty degrees in a tick, so
 * poses and a finger seen by the tick send the line aside. Metres (world lengths divided by the VR world scale) relative to the
 * player's feet, world axes: subtract the player's own position <em>of the same moment</em>, or walking counts as motion. Snap turns
 * and turning round with a still arm are taken out here. No client class: the game tests run it on a server.
 */
public final class SwingCast {
    /** Metres a second at the judged point (0.6 m up the rod) from which a hand moves; under it, it is as good as still. */
    public static final double CLEAR_SPEED = 0.8D;
    /**
     * The speed that casts as far as the tackle can. A real rod's peak is about 6 rad/s in a caster's hands; a controller weighs
     * nothing, and an arm with a snap of the wrist turns it two to three times as fast: 5 to 6 m/s relaxed, 11 to 14 thrown hard.
     */
    public static final double FULL_SPEED = 12.5D;
    /** Seconds before and after the finger opened in which the swing is looked for: fingers open early and late. */
    public static final double BEFORE = 0.3D;
    public static final double AFTER = 0.2D;
    /**
     * Seconds after the swing's fastest moment real fingers open (64 to 108 ms in a real session): the best timing, all of the speed
     * counts. So it does within {@link #WELL} of it; further off less and less, down to {@link #WORST} at {@link #BADLY}.
     */
    public static final double OPENS = 0.09D;
    private static final double WELL = 0.09D;
    private static final double BADLY = 0.2D;
    public static final double WORST = 0.8D;
    /** Metres the point gets from where it is at its fastest: a hand that trembles is quick for a moment and goes nowhere. */
    private static final double LEAST_WAY = 0.045D;
    /** Metres a second the arm itself has to go, with the turning of the body taken out. */
    private static final double OWN_SPEED = 0.75D;
    /** Shares of its motion the rod goes ahead of the look (an angler may look aside), or up while not wholly back, to be swung out. */
    private static final double AHEAD = -0.25D;
    private static final double UP = 0.35D;
    private static final double BACK = -0.6D;
    /**
     * The way is the tip's at the nearest moment to the opening that has this share of the swing's top speed; of a gentle toss only its
     * fastest moment tells the way through the tracker's noise.
     */
    private static final double GOING = 0.5D;
    private static final double GOING_GENTLY = 0.9D;
    private static final double GENTLE = 2.0D;
    private static final double BRISK = 5.0D;
    /**
     * A tip that goes nearly straight up or down has no way of its own (the least share of its motion along the level): then the rod's
     * counts, else the look's; from the second share on only the tip's.
     */
    private static final double LEVEL_SHARE = 0.35D;
    private static final double LEVEL_ALL = 0.75D;
    /** Seconds to either side of a moment its motion is read over: the noise of a tracker goes, a swing's turn stays. */
    private static final double READ = 0.03D;
    private static final int READ_LEAST = 3;
    /** Seconds the poses read have to lie apart: over less the noise alone looks like a moving hand. */
    private static final double READ_OVER = 0.025D;
    /** Metres along the rod the tip is, whose way the line flies. */
    private static final double TIP = 0.95D;
    private static final double MEMORY = 0.7D;
    /** Metres a second the point never reaches: the tracking came back elsewhere. A hard throw passes 20. */
    private static final double LOST_SPEED = 45.0D;

    /** A cast: where to (degrees, as a look) and how far, 0 to 1 of what the tackle can do. */
    public record Cast(float yaw, float power) {
    }

    /** One frame: the judged point and the tip from under the head (level) and over the feet, the rod's way and the look. */
    private record Pose(double time, Vec3 at, Vec3 tip, Vec3 rod, Vec3 look, double lookYaw) {
        Pose turned(double degrees) {
            return new Pose(time, Turns.turn(at, degrees), Turns.turn(tip, degrees), Turns.turn(rod, degrees), Turns.turn(look, degrees),
                    lookYaw + degrees);
        }
    }

    /** The motion round one pose, metres a second: of the point, of the tip, and how fast the arm itself went. */
    private record Motion(Pose pose, Vec3 point, Vec3 tip, double speed, double own) {
        boolean swings() {
            double ahead = point.dot(pose.look);
            return speed >= CLEAR_SPEED && own >= OWN_SPEED && (ahead >= AHEAD * speed || point.y >= UP * speed && ahead >= BACK * speed);
        }
    }

    private final RodPoint point = new RodPoint(LOST_SPEED);
    private final List<Pose> poses = new ArrayList<>();
    private double time;
    private double ease = 1.0D;
    private boolean wasHeld;
    /** When the finger opened, until what comes of it is known. */
    private double openedAt = Double.NaN;
    private String said = "";

    /**
     * The pose of this frame.
     *
     * @param palm    the palm of the rod's hand, metres from the player's feet
     * @param rod     the way the rod points
     * @param head    the eyes, metres from the player's feet
     * @param look    the way the head looks
     * @param held    whether the finger is on the line
     * @param seconds since the last pose
     * @return the cast, on the frame it is known: some hundredths of a second after the finger opened, or as a swing opened too early
     *     is at its fastest; else null
     */
    @Nullable
    public Cast tick(Vec3 palm, Vec3 rod, Vec3 head, Vec3 look, boolean held, double seconds) {
        boolean step = point.tick(palm, rod, head, look, seconds);
        if (Double.isFinite(seconds) && seconds > 0.0D) {
            time += seconds;
        }
        if (wasHeld && !held && !waits()) {
            openedAt = time;
        }
        wasHeld = held;
        if (point.lost()) {
            // The hand is seen somewhere else now: an open finger is judged by what was seen before.
            Cast cast = waits() ? letGo() : null;
            openedAt = Double.NaN;
            poses.clear();
            return cast;
        }
        if (step) {
            if (point.snapped() != 0.0D) {
                poses.replaceAll(pose -> pose.turned(point.snapped()));
            }
            remember(palm.subtract(head), palm.y, rod.normalize());
        }
        if (!waits() || !step || time < openedAt + READ || time < openedAt + AFTER && gathers()) {
            return null;
        }
        Cast cast = letGo();
        openedAt = Double.NaN;
        return cast;
    }

    /** No pose came for a while (the hand not seen): an open finger is judged by those there were. Null when it casts nothing. */
    @Nullable
    public Cast unseen() {
        Cast cast = waits() ? letGo() : null;
        openedAt = Double.NaN;
        return cast;
    }

    /** The finger opened while the hand was not seen. */
    public void open() {
        if (wasHeld && !waits()) {
            openedAt = time;
        }
        wasHeld = false;
    }

    /** How many times faster than it is every swing counts: above 1 for tired arms and small rooms. */
    public void ease(double factor) {
        ease = factor;
    }

    /** The rod was put away: whatever was swung is forgotten. */
    public void reset() {
        point.reset();
        poses.clear();
        wasHeld = false;
        openedAt = Double.NaN;
    }

    /** Whether the finger opened and it is not known yet what comes of it. */
    public boolean waits() {
        return !Double.isNaN(openedAt);
    }

    /** What the last finger opened was taken for, in numbers, or why it cast nothing: for the log. */
    public String said() {
        return said;
    }

    /** How far a swing of this speed casts, 0 to 1 of what the tackle can do: evenly further the faster. */
    public static float power(double speed) {
        return (float) Clamp.clamp((speed - CLEAR_SPEED) / (FULL_SPEED - CLEAR_SPEED), 0.0D, 1.0D);
    }

    private void remember(Vec3 palm, double height, Vec3 rod) {
        Vec3 low = new Vec3(palm.x, height, palm.z);
        poses.add(new Pose(time, low.add(rod.scale(RodPoint.ALONG)), low.add(rod.scale(TIP)), rod, point.look(), point.lookYaw()));
        int old = 0;
        while (time - poses.get(old).time > MEMORY) {
            old++;
        }
        poses.subList(0, old).clear();
    }

    /** Whether the swing still gathers way, or has not begun: worth waiting a moment for. */
    private boolean gathers() {
        double top = 0.0D;
        double now = 0.0D;
        for (int i = 0; i < poses.size() && poses.get(i).time <= time - READ; i++) {
            Motion motion = poses.get(i).time < openedAt - BEFORE ? null : motion(i);
            now = motion == null || !motion.swings() ? 0.0D : motion.speed;
            top = Math.max(top, now);
        }
        return top == 0.0D || now >= top;
    }

    /** What the finger just opened lets fly: the fastest swing about then, along the tip's way at the moment nearest to it. */
    @Nullable
    private Cast letGo() {
        Motion fastest = null;
        Motion released = null;
        List<Motion> motions = new ArrayList<>();
        for (int i = 0; i < poses.size(); i++) {
            Motion motion = poses.get(i).time < openedAt - BEFORE ? null : motion(i);
            if (motion == null) {
                continue;
            }
            motions.add(motion);
            if (released == null || away(motion) < away(released)) {
                released = motion;
            }
            if (motion.swings() && (fastest == null || motion.speed > fastest.speed)) {
                fastest = motion;
            }
        }
        if (released == null) {
            said = "none: the hand was not seen";
            return null;
        }
        if (fastest != null) {
            Vec3 middle = fastest.pose.at;
            if (motions.stream().allMatch(motion -> motion.pose.at.distanceTo(middle) < LEAST_WAY / ease)) {
                said = String.format(Locale.ROOT, "none: the hand trembled; %.2f m/s at most", fastest.speed);
                return null;
            }
        }
        if (fastest == null) {
            Motion most = motions.stream().max((one, two) -> Double.compare(one.speed, two.speed)).orElse(released);
            said = String.format(Locale.ROOT, "none: %s; %.2f m/s at most, %.2f as the finger opened, going %.2f %.2f %.2f, look %.2f %.2f",
                    most.speed < CLEAR_SPEED ? "the hand was still" : most.own < OWN_SPEED ? "turned round with the arm still" : "swung back or down",
                    most.speed, released.speed, most.point.x, most.point.y, most.point.z, most.pose.look.x, most.pose.look.z);
            return null;
        }
        Motion way = fastest;
        double going = fastest.speed * Mth.clampedMap(fastest.speed, GENTLE, BRISK, GOING_GENTLY, GOING);
        for (Motion motion : motions) {
            if (motion.swings() && motion.speed >= going && away(motion) < away(way)) {
                way = motion;
            }
        }
        double kept = Mth.clampedMap(Math.abs(openedAt - fastest.pose.time - OPENS), WELL, BADLY, 1.0D, WORST);
        float yaw = (float) Mth.wrapDegrees(heading(way));
        double raw = (fastest.speed * kept - CLEAR_SPEED) / (FULL_SPEED - CLEAR_SPEED);
        float power = power(fastest.speed * kept);
        said = String.format(Locale.ROOT, "%.2f m/s at most, %.2f as the finger opened %.0f ms after that, yaw %.1f (look %.1f off), %d poses; "
                        + "power %.2f%s", fastest.speed, released.speed, (openedAt - fastest.pose.time) * 1000.0D, yaw,
                Mth.wrapDegrees(yaw - Turns.yaw(way.pose.look)), motions.size(), power,
                raw > 1.0D ? String.format(Locale.ROOT, " (%.2f, capped by FULL_SPEED)", raw) : "");
        return new Cast(yaw, power);
    }

    private double away(Motion motion) {
        return Math.abs(motion.pose.time - openedAt);
    }

    private static double heading(Motion motion) {
        Vec3 look = motion.pose.look;
        Vec3 rod = motion.pose.rod;
        double held = Turns.yaw(rod.horizontalDistance() >= LEVEL_SHARE && rod.dot(look) > 0.0D ? rod : look);
        double along = motion.tip.horizontalDistance();
        if (motion.tip.dot(look) <= 2.0D * AHEAD * along) {
            return held;
        }
        double counts = Mth.clampedMap(along / motion.tip.length(), LEVEL_SHARE, LEVEL_ALL, 0.0D, 1.0D);
        return held + Mth.wrapDegrees(Turns.yaw(motion.tip) - held) * counts;
    }

    /** The motion at pose {@code index}: the straight line that fits the poses round it best; null with none beside it. */
    @Nullable
    private Motion motion(int index) {
        Pose middle = poses.get(index);
        int from = index;
        int to = index;
        while (from > 0 && middle.time - poses.get(from - 1).time <= READ) {
            from--;
        }
        while (to < poses.size() - 1 && poses.get(to + 1).time - middle.time <= READ) {
            to++;
        }
        if (to - from + 1 < READ_LEAST) {
            // Poses as slow as ticks: the ones beside it, whenever they were.
            from = Math.max(0, index - 1);
            to = Math.min(poses.size() - 1, index + 1);
        }
        if (poses.get(to).time - poses.get(from).time < READ_OVER) {
            return null;
        }
        double mean = 0.0D;
        for (int i = from; i <= to; i++) {
            mean += poses.get(i).time / (to - from + 1);
        }
        Vec3 at = Vec3.ZERO;
        Vec3 own = Vec3.ZERO;
        Vec3 tip = Vec3.ZERO;
        double spread = 0.0D;
        for (int i = from; i <= to; i++) {
            Pose pose = poses.get(i);
            double off = pose.time - mean;
            spread += off * off;
            at = at.add(pose.at.scale(off));
            tip = tip.add(pose.tip.scale(off));
            // The same with the head's turn taken out.
            own = own.add(Turns.turn(pose.at, middle.lookYaw - pose.lookYaw).scale(off));
        }
        if (spread < 1.0E-9D) {
            return null;
        }
        at = at.scale(ease / spread);
        return new Motion(middle, at, tip.scale(ease / spread), at.length(), own.length() * ease / spread);
    }
}
