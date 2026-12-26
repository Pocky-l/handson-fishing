package com.pockyl.handson_fishing.tackle;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.animal.AbstractFish;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import com.pockyl.handson_fishing.angler.Hints;
import com.pockyl.handson_fishing.compat.CrabbersDelight;
import com.pockyl.handson_fishing.life.Feed;

/** The float on the water with nothing on: coming to rest, lying still, reeled in empty. */
final class WaterStates {
    /** Blocks a tick the line comes in while reeling: a reel's retrieve, a pole's lift. */
    static final double REEL_PULL = 0.2D;
    static final double POLE_PULL = 0.1D;
    /** How close (blocks, level) an empty float reeled in comes to the angler, or to a pole's tip, before it leaves the water. */
    static final double REEL_IN = 1.5D;
    static final double POLE_IN = 0.6D;
    /** Ticks the float settles at least after it came down, before it lies still. */
    private static final int SETTLE_MIN = 12;
    /** How much of its slide a landed float keeps a tick (0.12 lost), and how quickly a reeled float takes up the pull. */
    private static final double SLIDE_GRIP = 0.12D;
    private static final double REEL_GRIP = 0.6D;
    /** Ticks between two soundings of the water under the float. */
    private static final int SOUND_EVERY = 40;
    /** Fish this close to the splash dart off. */
    private static final double SCARE = 2.5D;
    /**
     * A twitch: a short pull of the empty line (reeled this many ticks at least and at most), then let go, makes the bait jump and
     * catches the eye: this share of the wait left goes, once in so many ticks at most. A long reel is a retrieve, no twitch.
     */
    static final int TWITCH_MIN = 3;
    static final int TWITCH_MAX = 20;
    static final double TWITCH = 0.3D;
    static final int TWITCH_EVERY = 40;

    /** Ticks waited for a bite when the angler learns that a roof slows it, and that a twitch hurries it. */
    private static final int ROOF_TOLD = 100;
    static final int TWITCH_TOLD = 400;

    /** Blocks past its line's end from which a rod in a tracked hand lifts the float out of the water. */
    private static final double LIFTS = 0.2D;

    private WaterStates() {
    }

    /** Down on the water: the hook's depth is measured, fish by the splash dart off, the float bobs and comes to rest. */
    static final class Settle implements TackleState.Behaviour {
        @Override
        public void enter(TackleEntity tackle) {
            FloatPhysics.measure(tackle);
            if (!tackle.pole() && Spot.of(tackle) < Spot.POOR) {
                // Dropped by the feet over shallow water: the first time, the angler learns that fish keep off the bank.
                Hints.tell(tackle.angler(), Hints.CAST_FAR, Hints.AFTER_CATCH);
            }
            for (AbstractFish near : tackle.level().getEntitiesOfClass(AbstractFish.class, tackle.getBoundingBox().inflate(SCARE),
                    near -> !near.isNoAi())) {
                Vec3 away = near.position().subtract(tackle.position()).multiply(1.0D, 0.0D, 1.0D);
                if (away.lengthSqr() > 1.0E-4D) {
                    near.setDeltaMovement(away.normalize().scale(0.35D));
                    near.hasImpulse = true;
                }
            }
        }

        @Override
        public void tick(TackleEntity tackle) {
            if (!ride(tackle, Vec3.ZERO, SLIDE_GRIP)) {
                return;
            }
            if (tackle.reeling()) {
                tackle.to(TackleState.REEL);
            } else if (tackle.stateTicks >= SETTLE_MIN && tackle.water.still()) {
                tackle.to(TackleState.WAIT);
            }
        }
    }

    /** Lying on the water, drifting slowly out after a while; the reel draws it in while use is held. */
    static final class Wait implements TackleState.Behaviour {
        private final Drift drift = new Drift();

        @Override
        public void enter(TackleEntity tackle) {
            drift.reset(tackle);
        }

        @Override
        public void tick(TackleEntity tackle) {
            Vec3 carried = drift.pull(tackle, tackle.stateTicks);
            boolean on = ride(tackle, carried, carried.equals(Vec3.ZERO) ? REEL_GRIP : Drift.GRIP);
            if (!on && (tackle.isRemoved() || tackle.state() != TackleState.WAIT)) {
                // Out of the water or the cast ended; drifted against a bank it only stops there.
                return;
            }
            if (tackle.stateTicks % SOUND_EVERY == 0) {
                FloatPhysics.measure(tackle);
            }
            if (tackle.reeling()) {
                tackle.to(TackleState.REEL);
                return;
            }
            waiting(tackle);
        }
    }

    /**
     * The wait, with no particles and no wake: it runs as vanilla's (rain shortens it, a roof lengthens it, Lure and the bait's own
     * speed cut it), three times as long without bait, by the rod's bite rate, and by the water where the float lies ({@link Spot}:
     * slow by the bank and in the shallows, quick far out over deep water); then something comes. Reeling pauses it.
     */
    private static void waiting(TackleEntity tackle) {
        slowHints(tackle, ++tackle.onLine.waited);
        if (tackle.onLine.lureTicks < 0) {
            tackle.onLine.lureTicks = tackle.onLine.fullWait();
            CrabbersDelight.waiting(tackle);
            tackle.onLine.lureTicks += tackle.owed;
            tackle.owed = 0;
        }
        BlockPos above = tackle.blockPosition().above();
        int step = 1;
        if (tackle.randomSource().nextFloat() < 0.25F && tackle.level().isRainingAt(above)) {
            step++;
        }
        if (tackle.randomSource().nextFloat() < 0.5F && !tackle.level().canSeeSky(above)) {
            step--;
        }
        // The water's pace, its fraction carried by chance so the wait runs out on average at that speed.
        // Water where fish were fed lately (bread thrown in, ground bait) runs it out sooner.
        double paced = step * Spot.pace(Spot.of(tackle)) * Feed.pace(tackle.level(), tackle.position());
        int whole = (int) paced;
        tackle.onLine.lureTicks -= whole + (tackle.randomSource().nextDouble() < paced - whole ? 1 : 0);
        if (tackle.onLine.lureTicks <= 0) {
            tackle.onLine.somethingComes(null);
        }
    }

    /** The first time each: a roof over the float told of soon after the cast, the twitch once the wait has grown long. */
    private static void slowHints(TackleEntity tackle, int waited) {
        if (tackle.aloft()) {
            return;
        }
        // A tick later, so they stand behind a line being read.
        if (waited == ROOF_TOLD && tackle.level().dimensionType().hasSkyLight() && !tackle.level().canSeeSky(tackle.blockPosition().above())) {
            Hints.tell(tackle.angler(), Hints.ROOF, 1);
        } else if (waited == TWITCH_TOLD && !tackle.hands.active()) {
            Hints.tell(tackle.angler(), Hints.TWITCH, 1);
        }
    }

    /**
     * An empty line comes in while use is held, the float drawn over the water toward the angler (a pole's tip): it stops where
     * it is when use is let go, and leaves the water once it is close or at the bank.
     */
    static final class Reel implements TackleState.Behaviour {
        @Override
        public void tick(TackleEntity tackle) {
            Player angler = tackle.angler();
            if (angler == null) {
                return;
            }
            if (!tackle.reeling()) {
                // Let go: the float stops where it is, it does not coast on.
                tackle.water.stop();
                twitch(tackle);
                tackle.to(TackleState.WAIT);
                return;
            }
            Vec3 step = reelStep(tackle, angler);
            if (step == null || !ride(tackle, step, REEL_GRIP)) {
                if (!tackle.isRemoved()) {
                    tackle.lineOut();
                }
            }
        }
    }

    /**
     * A short pull let go makes the bait jump: a share of the wait left goes (not more often than {@link #TWITCH_EVERY}), so a far
     * cast worked in by twitches brings a bite sooner, while every pull brings the float nearer the bank.
     */
    private static void twitch(TackleEntity tackle) {
        Catch onLine = tackle.onLine;
        if (tackle.stateTicks < TWITCH_MIN || tackle.stateTicks > TWITCH_MAX || onLine.lureTicks <= 0
                || tackle.tickCount - onLine.twitchedAt < TWITCH_EVERY) {
            return;
        }
        onLine.twitchedAt = tackle.tickCount;
        onLine.lureTicks -= (int) Math.round(onLine.lureTicks * TWITCH);
    }

    /**
     * The reel's pull on an empty float this tick, blocks level; null when it has come in close enough to leave the water. With the
     * rod in a tracked hand the crank takes in line, slack first, and the float comes as far as the line then draws it to the tip.
     */
    static Vec3 reelStep(TackleEntity tackle, Player angler) {
        Vec3 tip = tackle.pole() ? null : tackle.rodTip();
        if (tip != null) {
            Vec3 in = tip.subtract(tackle.position()).multiply(1.0D, 0.0D, 1.0D);
            if (tackle.position().subtract(angler.position()).horizontalDistance() <= REEL_IN || in.length() <= 0.3D) {
                return null;
            }
            double blocks = REEL_PULL * tackle.stats().retrieve() * tackle.reelShare();
            tackle.takeIn(tip, blocks);
            double taut = tackle.position().distanceTo(tip) - tackle.lineLength(tip);
            return taut <= 0.0D ? Vec3.ZERO : in.normalize().scale(Math.min(taut, blocks));
        }
        Vec3 anchor = tackle.pole() ? tackle.poleTip(angler) : angler.position();
        Vec3 toward = new Vec3(anchor.x - tackle.getX(), 0.0D, anchor.z - tackle.getZ());
        double distance = toward.horizontalDistance();
        if (distance <= (tackle.pole() ? POLE_IN : REEL_IN)) {
            return null;
        }
        double pull = (tackle.pole() ? POLE_PULL : REEL_PULL * tackle.stats().retrieve()) * tackle.reelShare();
        return toward.scale(Math.min(pull, distance) / distance);
    }

    /**
     * The float rides the water one tick, drawn by {@code pull}, a pole's line holding it. False when it is out of the water (it
     * then lies on land) or the cast ended; at a bank the reel's pull ends the cast itself.
     */
    static boolean ride(TackleEntity tackle, Vec3 pull, double grip) {
        if (!WaterSurface.water(tackle.level(), tackle.blockPosition())
                && !WaterSurface.water(tackle.level(), tackle.blockPosition().below())) {
            tackle.to(TackleState.GROUND);
            return false;
        }
        boolean free = tackle.water.tick(tackle, pull, grip, 0.0D);
        Player angler = tackle.angler();
        Vec3 tip = tackle.rodTip();
        if (tip != null) {
            return held(tackle, tip) && (free || pull.equals(Vec3.ZERO));
        }
        if (tackle.pole() && angler != null && !tackle.water.holdOnLine(tackle, tackle.poleTip(angler), tackle.poleLine())) {
            // Walked away with the pole, or the tip too high: the line lifts the float out of the water.
            tackle.lineOut();
            return false;
        }
        return free || pull.equals(Vec3.ZERO);
    }

    /**
     * The line from a rod in a tracked hand holds the float: raised or drawn back, the rod drags it over the water once the line is
     * straight, and lifts it out where that goes no further, as high as the line is long or against the bank. False then.
     */
    private static boolean held(TackleEntity tackle, Vec3 tip) {
        double line = tackle.lineLength(tip);
        if (tackle.pole() && tackle.toHand(tip)) {
            // Raised, and the rig drawn to the bank: out it comes, however low the hand is held.
            tackle.liftedOut(tip);
            return false;
        }
        if (tackle.water.holdOnLine(tackle, tip, line)) {
            return true;
        }
        if (tackle.position().distanceTo(tip) - line < LIFTS) {
            // The line and the rod's own spring give that much: a float at its end does not hop in and out.
            return true;
        }
        tackle.liftedOut(tip);
        return false;
    }
}
