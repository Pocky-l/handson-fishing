package com.pockyl.handson_fishing.hands;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Tells a cast from the way the hand moves the rod: the line held (a finger on it, or the use button), the rod drawn back, up or
 * down, then swung forward, and the hand opened in time. The line flies the way the rod's point went at its fastest, as hard as it
 * went then, and in full only when the hand opens near that moment ({@link #timing}): the further off, early or late, the
 * shorter. Opened without a swing, or long before or after one, nothing flies; not opened, the line stays for the next
 * swing. An overhead swing, a sideways one, a gentle one from below and a flick of the wrist all cast.
 *
 * <p>Fed once a tick while no line is out, with the pose of that tick in real metres (world lengths divided by the VR world
 * scale) relative to the player's feet, world axes: subtract the player's own position <em>of the same moment</em>, or walking
 * counts as motion. The turning needs nothing: what the head's turn explains (a snap turn, turning round with the rod) is taken
 * out here. No client class: the game tests run it on a server.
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
    /** Seconds before the fastest moment, and after it, the hand may open for a cast in full: a hand opens rather late than early. */
    public static final double BEST_EARLY = 0.1D;
    public static final double BEST_LATE = 0.15D;
    /** Seconds before it, and after it, beyond which an opening hand casts nothing. */
    public static final double EARLY = 0.3D;
    public static final double LATE = 0.5D;
    /** What is left of a swing when the hand opens at the very end of those. */
    public static final float WORST = 0.55F;
    /** Slowed to this share of its fastest, a swing is over; so it is after so many seconds, whatever it does. */
    public static final double SLOWED = 0.6D;
    private static final double SETTLED = 0.35D;
    /** Metres the point goes back from the end of a swing by which the rod is drawn again: that swing casts no more. */
    private static final double DRAWS_AGAIN = 0.25D;
    /** The hand open, this share of the fastest is enough to know that it is past. */
    private static final double PAST = 0.92D;
    /** Seconds back the rod must have been drawn, and metres it must have come forward since. */
    public static final double MEMORY = 1.0D;
    public static final double LEAST_WAY = 0.2D;
    /** The rod counts as drawn when it pointed at least 40 degrees off the look (up, back, aside or down): this cosine at most. */
    private static final double DRAWN = 0.77D;
    /** At the fastest at least half of the speed is level, and the way within 75 degrees of the look: no back swing, no drop. */
    private static final double LEVEL_SHARE = 0.5D;
    private static final double AHEAD = 0.26D;
    /** A swing that rises this steeply (share of its speed) may be the rod being raised: it casts only if it ends ahead. */
    private static final double RISING = 0.35D;
    /** Where such a swing ends (cosine to the look): within 50 degrees of it; past 70 the rod goes on up and back. */
    private static final double ENDS_AHEAD = 0.64D;
    private static final double GOES_BACK = 0.34D;
    /** Metres under the eyes the point is down by the hip, and how far down the rod may point there when a swing ends. */
    private static final double LOW = 0.8D;
    private static final double LOW_ROD = -0.17D;
    /** Turning round with the rod: the head turned this far, half the rod's way round or more, up to this long ahead of it. */
    private static final double ROUND = 30.0D;
    private static final double ROUND_SHARE = 0.5D;
    private static final double ROUND_AHEAD = 0.3D;
    /** Seconds either side of the fastest moment the way is taken over. */
    private static final double AIM = 0.075D;

    /** A cast: where to (degrees, as a look), how hard against a click's, and how well the hand opened in time (1: just then). */
    public record Cast(float yaw, float pitch, float strength, float timing) {
    }

    private record Pose(double time, Vec3 at, Vec3 rod, double lookYaw, double bearing, Vec3 velocity, double speed) {
        Pose turned(double degrees) {
            return new Pose(time, Turns.turn(at, degrees), Turns.turn(rod, degrees), lookYaw + degrees, bearing + degrees,
                    Turns.turn(velocity, degrees), speed);
        }
    }

    private final RodPoint point = new RodPoint();
    private final Deque<Pose> poses = new ArrayDeque<>();
    private double time;
    private double bearing;
    private boolean wasHeld;
    private double openedAt = Double.NEGATIVE_INFINITY;
    /** The fastest moment of the swing going on. */
    @Nullable
    private Pose peak;
    /** The level way the line flies by that swing, once it is known for one that casts. */
    @Nullable
    private Vec3 way;
    /** How far the point got that way, and whether the swing has slowed since its fastest. */
    private double reached;
    private boolean slowed;
    /** This swing was none that casts: nothing more comes of it until it is over. */
    private boolean judged;

    /**
     * The pose of this tick.
     *
     * @param palm    the palm of the rod's hand, metres from the player's feet
     * @param rod     the way the rod points
     * @param head    the eyes, metres from the player's feet
     * @param look    the way the head looks
     * @param held    whether the line is held: a finger on it, or the use button
     * @param seconds since the last pose
     * @return the cast, on the tick the line leaves; else null
     */
    @Nullable
    public Cast tick(Vec3 palm, Vec3 rod, Vec3 head, Vec3 look, boolean held, double seconds) {
        boolean step = point.tick(palm, rod, head, look, seconds);
        if (point.lost()) {
            forget();
        }
        if (Double.isFinite(seconds) && seconds > 0.0D) {
            time += seconds;
        }
        if (wasHeld && !held) {
            openedAt = time;
        }
        wasHeld = held;
        if (!step) {
            return null;
        }
        if (point.snapped() != 0.0D) {
            turn(point.snapped());
        }
        Pose now = remember(rod.normalize());
        double pace = pace(now);
        if (judged) {
            judged = pace >= START_SPEED * SLOWED;
            return null;
        }
        boolean open = !held && time - openedAt <= EARLY + LATE;
        if ((held || open) && forward(now) && now.speed >= startSpeed(now) && (peak == null || slowed || now.speed > peak.speed)) {
            peak = now;
            way = null;
            slowed = false;
            return null;
        }
        if (peak == null) {
            return null;
        }
        slowed |= pace <= SLOWED * peak.speed;
        if (way == null) {
            judge(now, pace, open);
        }
        if (way == null) {
            return null;
        }
        double along = now.at.dot(way);
        reached = Math.max(reached, along);
        if (now.time - peak.time > LATE || along < reached - point.eased(DRAWS_AGAIN)) {
            // Held on to for too long, or drawn back already for the next swing.
            peak = null;
            return null;
        }
        if (!open) {
            return null;
        }
        if (openedAt < peak.time - EARLY) {
            // Let go before this swing had well begun.
            drop();
            return null;
        }
        return cast();
    }

    private Cast cast() {
        float timing = timing(openedAt - peak.time);
        Cast cast = new Cast((float) Mth.wrapDegrees(Turns.yaw(way)), 0.0F, Math.max(LEAST_STRENGTH, strength(peak.speed) * timing), timing);
        drop();
        openedAt = Double.NEGATIVE_INFINITY;
        return cast;
    }

    /**
     * What a swing is worth when the hand opens {@code after} seconds after its fastest moment (before it: below 0): all of it
     * round that moment, less and less to either side, {@link #WORST} at the ends.
     */
    public static float timing(double after) {
        double off = after < 0.0D ? (-after - BEST_EARLY) / (EARLY - BEST_EARLY) : (after - BEST_LATE) / (LATE - BEST_LATE);
        return (float) Mth.clampedLerp(1.0D, WORST, off);
    }

    /** How many times harder than it is every swing counts: above 1 for tired arms and small rooms. */
    public void ease(double factor) {
        point.ease(factor);
    }

    /** The line is out, or the rod put away: whatever was swung is forgotten. */
    public void reset() {
        point.reset();
        forget();
        wasHeld = false;
        openedAt = Double.NEGATIVE_INFINITY;
    }

    private void forget() {
        poses.clear();
        peak = null;
        way = null;
        judged = false;
    }

    /** How hard a swing with this fastest speed casts. */
    public static float strength(double speed) {
        if (speed <= CALM_SPEED) {
            return (float) Mth.clampedMap(speed, START_SPEED, CALM_SPEED, LEAST_STRENGTH, 1.0D);
        }
        return (float) Mth.clampedMap(speed, CALM_SPEED, HARD_SPEED, 1.0D, MOST_STRENGTH);
    }

    private void turn(double degrees) {
        Deque<Pose> turned = new ArrayDeque<>(poses.size());
        for (Pose pose : poses) {
            turned.add(pose.turned(degrees));
        }
        poses.clear();
        poses.addAll(turned);
        bearing += degrees;
        if (peak != null) {
            peak = peak.turned(degrees);
        }
        if (way != null) {
            way = Turns.turn(way, degrees);
        }
    }

    private Pose remember(Vec3 rod) {
        Vec3 at = point.at();
        if (at.horizontalDistance() > 0.15D) {
            // Over the head the point has no bearing of its own: the last one stands.
            bearing += Mth.wrapDegrees(Turns.yaw(at) - bearing);
        }
        Pose now = new Pose(time, at, rod, point.lookYaw(), bearing, point.velocity(), point.speed());
        poses.addLast(now);
        while (time - poses.getFirst().time > MEMORY + LATE) {
            poses.removeFirst();
        }
        return now;
    }

    private static double startSpeed(Pose pose) {
        return pose.at.y < -LOW ? LOW_START_SPEED : START_SPEED;
    }

    /** Whether the point goes ahead: level enough, and not aside or back from the look. */
    private boolean forward(Pose pose) {
        double all = pose.velocity.length();
        double level = pose.velocity.horizontalDistance();
        return level >= LEVEL_SHARE * all && pose.velocity.dot(point.look()) >= AHEAD * level;
    }

    /** The speed a swing is slowing by: once it no longer goes ahead only what is left of that counts. */
    private double pace(Pose now) {
        return forward(now) ? now.speed : Mth.clamp(now.velocity.dot(point.look()), 0.0D, now.speed);
    }

    /** The swing is past its fastest: it is one that casts ({@link #way}), it may still become one, or it was none. */
    private void judge(Pose now, double pace, boolean open) {
        double since = now.time - peak.time;
        boolean low = peak.at.y < -LOW;
        double ahead = now.rod.dot(point.look());
        boolean late = since >= SETTLED;
        if (peak.velocity.y > RISING * peak.velocity.length()) {
            if (ahead < GOES_BACK || late && ahead < ENDS_AHEAD) {
                // Not swung from below but raised, on its way back over the shoulder.
                drop();
                return;
            }
            if (!late && (now.speed > SLOWED * peak.speed || ahead < ENDS_AHEAD)) {
                return;
            }
        } else if (!late && pace > (open ? PAST : SLOWED) * peak.speed) {
            return;
        }
        // An arm swinging along by the hip never brings the rod up; a cast from below does, a moment later.
        Vec3 flies = low && now.rod.y < LOW_ROD ? null : flies();
        if (flies != null && flies.dot(point.look()) >= AHEAD && drawn(now, flies)) {
            way = flies;
            reached = now.at.dot(flies);
        } else if (late) {
            drop();
        }
    }

    private void drop() {
        peak = null;
        way = null;
        judged = true;
    }

    /**
     * The level way the line flies: the way the point went round its fastest moment. In a level swing the point goes aside of what is
     * swung at, for the rod is still on its way there: such a swing flies between the point's way and the rod's, about where the
     * rod comes to point.
     */
    @Nullable
    private Vec3 flies() {
        Vec3 sum = Vec3.ZERO;
        for (Pose pose : poses) {
            if (Math.abs(pose.time - peak.time) <= AIM && pose.speed >= SLOWED * peak.speed) {
                sum = sum.add(Turns.level(pose.velocity));
            }
        }
        if (sum.lengthSqr() < 1.0E-6D) {
            return null;
        }
        // Upright for a level swing, level for an overhead one.
        Vec3 axle = peak.rod.cross(peak.velocity).normalize();
        Vec3 flies = sum.normalize().add(Turns.level(peak.rod).scale(axle.y * axle.y));
        return flies.lengthSqr() < 1.0E-6D ? null : flies.normalize();
    }

    /** Whether the rod was drawn within the last second and came forward from there by the arm, not by turning round. */
    private boolean drawn(Pose now, Vec3 flies) {
        Pose back = null;
        for (Pose pose : poses) {
            if (peak.time - pose.time <= MEMORY && pose.time <= peak.time
                    && (back == null || pose.at.dot(flies) < back.at.dot(flies))) {
                back = pose;
            }
        }
        if (back == null || now.at.subtract(back.at).dot(flies) < point.eased(LEAST_WAY) || back.rod.dot(point.look()) > DRAWN) {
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
}
