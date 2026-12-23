package com.pockyl.handson_fishing.hands;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Tells a cast from the way the hand moves the rod: the line held (the trigger), the rod swung, and the finger opened in the swing. The
 * line flies the level way the rod's tip was moving as the finger opened, as hard as the rod went round then: opened too early the
 * swing has not gathered way yet, opened too late it has lost it, so the time to let go is found by the arm and not by a rule.
 * Opened with no swing, nothing flies; not opened, the line stays for the next swing. An overhead swing, a sideways one, a gentle
 * one from below and a flick of the wrist all cast.
 *
 * <p>Fed once a <em>frame</em> while no line is out, with the finger as it is in that frame: a rod turns thirty degrees in a tick, so
 * poses and a finger seen by the tick send the line aside. Metres (world lengths divided by the VR world scale) relative to the
 * player's feet, world axes: subtract the player's own position <em>of the same moment</em>, or walking counts as motion. Slower
 * poses (a tick's) do, only less exactly. The turning needs nothing: what the head's turn explains (a snap turn, turning round with
 * the rod) is taken out here. No client class: the game tests run it on a server.
 */
public final class SwingCast {
    /** Metres a second at the judged point (0.6 m up the rod) from which a forward swing casts: a lowered rod reaches 2.6 at most. */
    public static final double START_SPEED = 2.7D;
    /** The same for a swing down by the hip: an arm swinging along in walking reaches 2.7 there. */
    public static final double LOW_START_SPEED = 3.0D;
    /** The speed of a relaxed swing, which casts as a click does (strength 1), and of a hard one, which casts as a full charge. */
    public static final double CALM_SPEED = 4.5D;
    public static final double HARD_SPEED = 7.5D;
    /** What a cast can be: a mouse player's least worth and most (the full charge). */
    public static final float LEAST_STRENGTH = 0.45F;
    public static final float MOST_STRENGTH = 1.35F;
    /** Seconds before the finger opened of which the fastest counts: an arm slows as its finger opens. */
    public static final double FASTEST_IN = 0.1D;
    /** Seconds after a swing the finger may open and still cast by its last good moment, the less the later, down to {@link #WORST}. */
    public static final double LATE = 0.25D;
    /** Seconds before a swing has gathered way the finger may open and still cast by it. */
    public static final double EARLY = 0.12D;
    public static final float WORST = 0.6F;
    /** Slowed to this share of its fastest a swing tells no way any more: the rod comes to rest, or falls. */
    private static final double SLOWED = 0.5D;
    /** Seconds to either side of a moment its motion is read over: the noise of a tracker goes, a swing's turn stays. */
    private static final double READ = 0.03D;
    private static final int READ_LEAST = 3;
    /** Metres along the rod the tip is, whose way the line flies. */
    private static final double TIP = 0.95D;
    /** Seconds back from which the point must have come, and metres it must have come forward since. */
    public static final double MEMORY = 1.0D;
    public static final double LEAST_WAY = 0.2D;
    /** At least half of the speed is level, and the way within 75 degrees of the look: no back swing, no drop. */
    private static final double LEVEL_SHARE = 0.5D;
    private static final double AHEAD = 0.26D;
    /** Metres under the eyes the point is down by the hip, and how far down the rod may point there. */
    private static final double LOW = 0.8D;
    private static final double LOW_ROD = -0.7D;
    /** Turning round with the rod: the head turned this far, half the rod's way round or more, up to this long ahead of it. */
    private static final double ROUND = 30.0D;
    private static final double ROUND_SHARE = 0.5D;
    private static final double ROUND_AHEAD = 0.3D;

    /** A cast: where to (degrees, as a look) and how hard against a click's. */
    public record Cast(float yaw, float pitch, float strength) {
    }

    /** One frame: the judged point and the tip from the head, the rod's way, the head's yaw, the point's bearing counted on. */
    private record Pose(double time, Vec3 at, Vec3 tip, Vec3 rod, Vec3 look, double lookYaw, double bearing) {
        Pose turned(double degrees) {
            return new Pose(time, Turns.turn(at, degrees), Turns.turn(tip, degrees), Turns.turn(rod, degrees), Turns.turn(look, degrees),
                    lookYaw + degrees, bearing + degrees);
        }
    }

    /** The motion round one pose: metres a second of the point and of the tip, and how fast the rod itself went. */
    private record Motion(Pose pose, Vec3 point, Vec3 tip, double speed) {
    }

    private final RodPoint point = new RodPoint();
    private final List<Pose> poses = new ArrayList<>();
    private double time;
    private double bearing;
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
     * @return the cast, on the frame the line leaves: some hundredths of a second after the finger opened; else null
     */
    @Nullable
    public Cast tick(Vec3 palm, Vec3 rod, Vec3 head, Vec3 look, boolean held, double seconds) {
        boolean step = point.tick(palm, rod, head, look, seconds);
        if (point.lost()) {
            poses.clear();
        }
        if (Double.isFinite(seconds) && seconds > 0.0D) {
            time += seconds;
        }
        if (held) {
            openedAt = Double.NaN;
        } else if (wasHeld) {
            openedAt = time;
        }
        wasHeld = held;
        if (!step) {
            return null;
        }
        if (point.snapped() != 0.0D) {
            bearing += point.snapped();
            poses.replaceAll(pose -> pose.turned(point.snapped()));
        }
        remember(palm.subtract(head), rod.normalize());
        if (Double.isNaN(openedAt) || time < openedAt + READ) {
            return null;
        }
        Cast cast = letGo();
        if (cast != null || time >= openedAt + EARLY + READ) {
            openedAt = Double.NaN;
        }
        return cast;
    }

    /** How many times harder than it is every swing counts: above 1 for tired arms and small rooms. */
    public void ease(double factor) {
        ease = factor;
    }

    /** The line is out, or the rod put away: whatever was swung is forgotten. */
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

    /** What the last finger let go was taken for, in numbers: for the log. */
    public String said() {
        return said;
    }

    /** How hard a swing of this speed casts. */
    public static float strength(double speed) {
        if (speed <= CALM_SPEED) {
            return (float) Mth.clampedMap(speed, START_SPEED, CALM_SPEED, LEAST_STRENGTH, 1.0D);
        }
        return (float) Mth.clampedMap(speed, CALM_SPEED, HARD_SPEED, 1.0D, MOST_STRENGTH);
    }

    private void remember(Vec3 palm, Vec3 rod) {
        Vec3 at = point.at();
        if (at.horizontalDistance() > 0.15D) {
            // Over the head the point has no bearing of its own: the last one stands.
            bearing += Mth.wrapDegrees(Turns.yaw(at) - bearing);
        }
        poses.add(new Pose(time, at, palm.add(rod.scale(TIP)), rod, point.look(), point.lookYaw(), bearing));
        int old = 0;
        while (time - poses.get(old).time > MEMORY + LATE + ROUND_AHEAD) {
            old++;
        }
        poses.subList(0, old).clear();
    }

    /** What the finger just opened lets fly: by the moment it opened, else by the last good one before it, else by the first after. */
    @Nullable
    private Cast letGo() {
        int last = poses.size() - 1;
        int opened = last;
        while (opened > 0 && poses.get(opened - 1).time >= openedAt) {
            opened--;
        }
        double fastest = 0.0D;
        Motion way = null;
        for (int i = opened; i >= 0 && poses.get(i).time >= openedAt - LATE - FASTEST_IN; i--) {
            Motion motion = motion(i);
            if (motion == null) {
                break;
            }
            boolean good = swings(motion);
            if (way == null) {
                if (good && motion.speed >= SLOWED * fastestAbout(i)) {
                    way = motion;
                } else if (openedAt - poses.get(i).time > LATE) {
                    break;
                }
            }
            if (way != null) {
                if (way.pose.time - poses.get(i).time > FASTEST_IN) {
                    break;
                }
                if (good) {
                    fastest = Math.max(fastest, motion.speed);
                }
            }
        }
        if (way == null) {
            // Opened a little before the swing had gathered way: it flies as soon as it has, no harder than it began.
            for (int i = opened + 1; i <= last && poses.get(i).time <= time - READ && way == null; i++) {
                Motion motion = motion(i);
                if (motion != null && swings(motion)) {
                    way = motion;
                    fastest = motion.speed;
                }
            }
        }
        double after = way == null ? 0.0D : openedAt - way.pose.time;
        if (way == null) {
            Motion now = motion(opened);
            said = now == null ? "no swing" : String.format(java.util.Locale.ROOT, "no swing: %.2f m/s at the point, way %.2f %.2f %.2f", now.speed,
                    now.point.x, now.point.y, now.point.z);
            return null;
        }
        float strength = Math.max(LEAST_STRENGTH, strength(fastest) * (float) Mth.clampedMap(after, READ, LATE, 1.0D, WORST));
        float yaw = (float) Mth.wrapDegrees(Turns.yaw(way.tip));
        said = String.format(java.util.Locale.ROOT, "yaw %.1f, strength %.2f: %.2f m/s, %.0f ms after the swing, look %.1f off, %d frames in 0.1 s", yaw,
                strength, fastest, after * 1000.0D, Mth.wrapDegrees(yaw - Turns.yaw(way.pose.look)), frames());
        return new Cast(yaw, 0.0F, strength);
    }

    private int frames() {
        return (int) poses.stream().filter(pose -> Math.abs(pose.time - openedAt + 0.05D) <= 0.05D).count();
    }

    /** The rod's fastest within {@link #LATE} before pose {@code index}. */
    private double fastestAbout(int index) {
        double fastest = 0.0D;
        for (int i = index; i >= 0 && poses.get(index).time - poses.get(i).time <= LATE; i--) {
            Motion motion = motion(i);
            fastest = motion == null ? fastest : Math.max(fastest, motion.speed);
        }
        return fastest;
    }

    /** Whether the rod swings a line out at that moment. */
    private boolean swings(Motion motion) {
        Pose pose = motion.pose;
        double level = motion.point.horizontalDistance();
        boolean low = pose.at.y < -LOW;
        return motion.speed >= (low ? LOW_START_SPEED : START_SPEED) && level >= LEVEL_SHARE * motion.point.length()
                && motion.point.dot(pose.look) >= AHEAD * level && !(low && pose.rod.y < LOW_ROD) && came(pose, Turns.level(motion.point).normalize());
    }

    /** Whether the point came that way from behind within the last second, by the arm and not by turning round. */
    private boolean came(Pose now, Vec3 way) {
        Pose back = now;
        for (Pose pose : poses) {
            if (pose.time <= now.time && now.time - pose.time <= MEMORY && pose.at.dot(way) < back.at.dot(way)) {
                back = pose;
            }
        }
        if (now.at.subtract(back.at).dot(way) < LEAST_WAY / ease) {
            return false;
        }
        double lookFrom = back.lookYaw;
        for (Pose pose : poses) {
            if (back.time - pose.time <= ROUND_AHEAD) {
                lookFrom = pose.lookYaw;
                break;
            }
        }
        double looked = now.lookYaw - lookFrom;
        double round = now.bearing - back.bearing;
        double radius = (now.at.horizontalDistance() + back.at.horizontalDistance()) * 0.5D;
        double arc = 2.0D * radius * Math.sin(Math.min(180.0D, Math.abs(round)) * 0.5D * Mth.DEG_TO_RAD);
        boolean wheeled = Math.abs(looked) >= ROUND && looked * round > 0.0D && Math.abs(looked) >= ROUND_SHARE * Math.abs(round)
                && arc >= 0.6D * now.at.distanceTo(back.at);
        return !wheeled;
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
        if (from == to) {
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
        at = at.scale(1.0D / spread);
        return new Motion(middle, at, tip.scale(1.0D / spread), Math.min(at.length(), own.length() / spread) * ease);
    }
}
