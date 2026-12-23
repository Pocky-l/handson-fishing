package com.pockyl.handson_fishing.tackle;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import com.pockyl.handson_fishing.angler.Hints;
import com.pockyl.handson_fishing.port.Clamp;

/**
 * A spoon under the water: no float, no wait. Left alone it flutters down a little and lies still, and nothing comes; reeled,
 * it swims in toward the angler, and on any tick it moves a predator may dart at it from below and grab it. Then a fresh click
 * hooks the fish (the held reel never does), and the fight is a float's. In by the angler or at the bank it leaves the water:
 * float fishing is waiting, spoon fishing is walking the bank and casting.
 */
final class SpoonStates {
    /** Blocks under the surface a spoon left alone sinks to at most, and the depth a reeled one rises to. */
    static final double SINK_TO = 1.5D;
    static final double SWIM_AT = 0.7D;
    /** Blocks over the bottom a spoon keeps at the least. */
    static final double OVER_BOTTOM = 0.15D;
    /** Blocks a tick a spoon flutters down, and rises while reeled. */
    static final double FLUTTER = 0.07D;
    static final double RISE = 0.01D;
    /** Ticks between two soundings of the water under the spoon (the water's worth, {@link Spot}). */
    private static final int SOUND_EVERY = 20;
    /**
     * The chance a predator comes for a moving spoon in a tick, in plain water by a plain rod: about every second retrieve from good
     * water. Quicker far out over deep water ({@link Spot#pace}), by the rod's bite rate and a fifth more a level of Lure.
     */
    static final float BITE_CHANCE = 1.0F / 150.0F;
    static final float LURE_BONUS = 0.2F;
    /** The line's tension while a spoon is reeled: drawn up off its hanging curve, never near its top. */
    static final float REELED_TENSION = 0.35F;
    /** Blocks a tick a predator darts at the spoon, and ticks it may take before it gives up. */
    static final double DASH = 0.35D;
    private static final int DASH_LIMIT = 40;
    /** A predator that came from out of sight, further off, gives up the chase after this many ticks all told. */
    private static final int CHASE_LIMIT = 200;
    /** Within this of the spoon the dash counts toward {@link #DASH_LIMIT}. */
    private static final double DASH_CLOSE = 4.0D;
    /** How near its mouth must come to the spoon to grab it. */
    private static final double GRAB = 0.45D;
    /** Ticks the fish holds the spoon before it lets go, before the rod's sensitivity; the line's tension meanwhile. */
    static final int HIT_WINDOW = 30;
    /** Ticks more a tracked hand (VR) has: it lifts a whole rod where a finger clicks. */
    static final int HAND_LATE = 20;
    static final float HIT_TENSION = 0.9F;
    /** Blocks a tick the fish holding the spoon swims off. */
    private static final double HOLD_SWIM = 0.05D;

    /** The most a rod in a tracked hand draws the spoon a tick, blocks. */
    private static final double MOST_DRAWN = 0.6D;

    private SpoonStates() {
    }

    /** The spoon in the water: sinks while left, swims in while reeled; a predator may come while it moves. */
    static final class Swim implements TackleState.Behaviour {
        @Override
        public void enter(TackleEntity tackle) {
            FloatPhysics.measure(tackle);
        }

        @Override
        public void tick(TackleEntity tackle) {
            if (!swim(tackle)) {
                return;
            }
            float tension = tackle.reeling() ? REELED_TENSION : 0.0F;
            if (tackle.tension() != tension) {
                tackle.setTension(tension);
            }
            if (tackle.stateTicks % SOUND_EVERY == 0) {
                FloatPhysics.measure(tackle);
            }
            if (tackle.reeling() && tackle.randomSource().nextFloat() < biteChance(tackle) * tackle.reelShare()) {
                tackle.onLine.spoonBite();
            }
        }
    }

    /** A predator darts at the spoon from below; the retrieve goes on until it grabs or veers off. */
    static final class Chase implements TackleState.Behaviour {
        private int ticks;
        private int close;

        @Override
        public void enter(TackleEntity tackle) {
            ticks = 0;
            close = 0;
        }

        @Override
        public void tick(TackleEntity tackle) {
            LiveFish fish = tackle.onLine.fish;
            if (fish == null || !fish.alive()) {
                tackle.onLine.fishGone();
                tackle.to(TackleState.SPOON);
                return;
            }
            if (!swim(tackle)) {
                return;
            }
            Vec3 spoon = tackle.position();
            fish.swimTo(spoon, null, DASH);
            // The dash is short once at the spoon; one coming from further off has the time to reach it.
            Vec3 mouth = LiveFish.mouth(fish.entity(), 1.0F);
            if (mouth.distanceTo(spoon) < DASH_CLOSE) {
                close++;
            }
            if (close > DASH_LIMIT || ++ticks > CHASE_LIMIT) {
                tackle.to(TackleState.SPOON);
                return;
            }
            if (mouth.distanceTo(spoon) > GRAB) {
                return;
            }
            if (tackle.onLine.wary && tackle.onLine.turnAway() != Catch.TurnAway.NONE) {
                // The follow: it comes right up to the spoon and turns away at the last moment in a swirl.
                tackle.level().broadcastEntityEvent(tackle, TackleEntity.GONE_EVENT);
                tackle.to(TackleState.SPOON);
                return;
            }
            tackle.to(TackleState.HIT);
        }
    }

    /**
     * The fish has the spoon: it holds the line straight and swims off with it, down and away. A fresh click hooks it
     * ({@link TackleEntity#strikeSpoon}); held through the window, the fish lets go and the retrieve goes on.
     */
    static final class Hit implements TackleState.Behaviour {
        int left;
        private float heading;

        @Override
        public void enter(TackleEntity tackle) {
            left = tackle.onLine.strikeWindow() + (tackle.hands.active() ? HAND_LATE : 0);
            tackle.reelTicks = 0;
            tackle.setTension(HIT_TENSION);
            tackle.setFlags(TackleEntity.HOLDS);
            Player angler = tackle.angler();
            heading = angler == null ? tackle.randomSource().nextFloat() * Mth.TWO_PI : tackle.onLine.awayFrom(angler);
            Hints.tell(angler, Hints.SPOON_HIT);
        }

        @Override
        public void tick(TackleEntity tackle) {
            LiveFish fish = tackle.onLine.fish;
            if (fish == null || !fish.alive()) {
                tackle.onLine.restart();
                return;
            }
            if (tackle.struckEarly()) {
                return;
            }
            heading += (float) tackle.randomSource().triangle(0.0D, 0.08D);
            Vec3 at = fish.position();
            double vx = Mth.cos(heading) * HOLD_SWIM;
            double vz = Mth.sin(heading) * HOLD_SWIM;
            if (!WaterSurface.open(tackle.level(), at.x + vx * 6.0D, at.y + 0.1D, at.z + vz * 6.0D)) {
                heading += Mth.HALF_PI;
                vx = 0.0D;
                vz = 0.0D;
            }
            double floor = WaterSurface.floor(tackle.level(), at.add(0.0D, 0.1D, 0.0D));
            double vy = Clamp.clamp((floor + 0.4D - at.y) * 0.05D, -0.03D, 0.0D);
            fish.swimFacing(new Vec3(vx, vy, vz), Mth.cos(heading), Mth.sin(heading), 6.0F);
            tackle.water.drag(tackle, LiveFish.mouth(fish.entity(), 1.0F), tackle.tension());
            if (--left <= 0) {
                // Held too long without a strike: it spits the spoon out.
                tackle.lost("no strike while it had the spoon");
                tackle.level().broadcastEntityEvent(tackle, TackleEntity.GONE_EVENT);
                tackle.onLine.restart();
            }
        }

        @Override
        public void exit(TackleEntity tackle) {
            tackle.setTension(0.0F);
        }
    }

    /** The chance this tick that a predator comes for the moving spoon. */
    static float biteChance(TackleEntity tackle) {
        if (tackle.onLine.eager) {
            return 1.0F;
        }
        return (float) (BITE_CHANCE * Spot.pace(Spot.of(tackle)) / tackle.stats().bite() * (1.0F + LURE_BONUS * tackle.onLine.lureSpeed));
    }

    /**
     * The spoon's tick in the water: reeled, it comes in level toward the angler, rising slowly toward {@link #SWIM_AT}; left alone it
     * flutters down to {@link #SINK_TO} or the bottom. False when the cast ended or left the water (in by the angler, at the
     * bank, or the water gone under it).
     */
    static boolean swim(TackleEntity tackle) {
        Level level = tackle.level();
        Player angler = tackle.angler();
        if (angler == null) {
            return false;
        }
        Vec3 at = tackle.position();
        if (!WaterSurface.water(level, tackle.blockPosition())) {
            tackle.setDeltaMovement(Vec3.ZERO);
            tackle.to(TackleState.GROUND);
            return false;
        }
        double surface = WaterSurface.at(level, at);
        if (Double.isNaN(surface)) {
            surface = at.y + 0.2D;
        }
        double floor = WaterSurface.floor(level, at);
        double low = Math.min(surface - 0.1D, Math.max(floor + OVER_BOTTOM, surface - SINK_TO));
        Vec3 step;
        Vec3 tip = tackle.rodTip();
        double pull = WaterStates.REEL_PULL * tackle.stats().retrieve() * tackle.reelShare();
        double taut = 0.0D;
        if (tip != null) {
            // In a tracked hand the crank takes in line, and what draws the spoon is the line, straight from the tip.
            if (tackle.reeling()) {
                tackle.takeIn(tip, pull);
            }
            taut = Math.min(MOST_DRAWN, Math.max(0.0D, at.distanceTo(tip) - tackle.lineLength(tip)));
            pull = taut;
        }
        if (tackle.reeling() || taut > 0.0D) {
            Vec3 toward = tackle.reelTip(angler).subtract(at).multiply(1.0D, 0.0D, 1.0D);
            double distance = toward.horizontalDistance();
            if (tackle.reeling() && at.subtract(angler.position()).horizontalDistance() <= WaterStates.REEL_IN || distance < 0.1D) {
                tackle.lineOut();
                return false;
            }
            double high = Math.max(low, surface - SWIM_AT);
            double vy = Clamp.clamp(high - at.y, -FLUTTER, RISE);
            if (at.y < low) {
                // The bottom comes up toward the bank: the spoon rides up over it.
                vy = Math.min(low - at.y, FLUTTER);
            }
            step = toward.scale(Math.min(pull, distance) / distance).add(0.0D, vy, 0.0D);
        } else {
            step = new Vec3(0.0D, Clamp.clamp(low - at.y, -FLUTTER, FLUTTER), 0.0D);
        }
        Vec3 next = at.add(step);
        if (!WaterSurface.water(level, BlockPos.containing(next))) {
            Vec3 over = next.add(0.0D, 0.3D, 0.0D);
            boolean moving = step.horizontalDistanceSqr() > 1.0E-6D;
            if (moving && WaterSurface.water(level, BlockPos.containing(over)) && over.y < surface - 0.05D) {
                next = over;
            } else if (step.horizontalDistanceSqr() > 1.0E-6D) {
                if (tip != null && !tackle.reeling()) {
                    // The rod alone lifts it over the bank: it hangs on the line and may go back in.
                    tackle.liftedOut(tip);
                    return false;
                }
                // At the bank: out of the water, cast again.
                tackle.lineOut();
                return false;
            } else {
                next = at;
            }
        }
        tackle.setPos(next.x, next.y, next.z);
        if (step.horizontalDistanceSqr() > 1.0E-6D) {
            tackle.setYRot((float) (Mth.atan2(-step.x, step.z) * Mth.RAD_TO_DEG));
        }
        return true;
    }
}
