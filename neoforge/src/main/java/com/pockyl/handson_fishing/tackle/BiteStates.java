package com.pockyl.handson_fishing.tackle;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import com.pockyl.handson_fishing.angler.Hints;
import com.pockyl.handson_fishing.port.Clamp;

/**
 * Something at the bait: a fish swimming to it and circling it, its nibbles, its take, or the hook snagged on the bottom. Each a
 * state of its own with its own counters, made per tackle.
 */
final class BiteStates {
    /** Ticks a fish may take to reach the hook before it gives up (stuck on the way). */
    private static final int APPROACH_LIMIT = 300;
    /** How fast a shy fish darts off, startled; one too strong for the tackle swims off calmly. */
    private static final double SHY_DART = 0.3D;
    private static final double CALM_OFF = 0.12D;
    /** How far a nibble tugs the float down at most, blocks a tick (a quill's further, by the rod's sensitivity). */
    private static final double NIBBLE_TUG = -0.1D;
    /** How far under its rest a snagged float lies, and how far it leans toward the line. */
    static final double SNAG_DIP = -0.1D;
    static final float SNAG_TILT = 0.3F;
    /** How far under the surface a fish bitten unseen draws the float. */
    private static final double UNSEEN_UNDER = 0.3D;
    /** Ticks more a tracked hand (VR) has: its motion, and the headset's picture of the float, come later than a button's. */
    static final int HAND_LATE = 12;
    /** Ticks the float may be out of the water while something is at the bait before it is gone. */
    private static final int OUT_LIMIT = 20;

    private BiteStates() {
    }

    /**
     * The fish swims in to the hook, then circles the bait, looking it over; then it tries it, or now and then turns away and
     * the wait goes on (half as long). Reeled meanwhile, it follows the moving bait.
     */
    static final class Approach implements TackleState.Behaviour {
        private int ticks;
        private boolean circling;
        private int circleTicks;
        private float circleAngle;
        private float circleTurn;

        @Override
        public void enter(TackleEntity tackle) {
            ticks = 0;
            circling = false;
        }

        @Override
        public void tick(TackleEntity tackle) {
            LiveFish fish = tackle.onLine.fish;
            if (fish == null || !fish.alive()) {
                tackle.onLine.fishGone();
                tackle.to(TackleState.WAIT);
                return;
            }
            Player angler = tackle.angler();
            Vec3 pull = Vec3.ZERO;
            if (tackle.reeling() && angler != null) {
                pull = WaterStates.reelStep(tackle, angler);
                if (pull == null) {
                    tackle.lineOut();
                    return;
                }
            }
            if (!WaterStates.ride(tackle, pull, 0.6D)) {
                if (!pull.equals(Vec3.ZERO) && !tackle.isRemoved() && tackle.state() == TackleState.APPROACH) {
                    tackle.lineOut();
                }
                return;
            }
            Vec3 hook = tackle.hookPoint();
            Vec3 mouth = LiveFish.mouth(fish.entity(), 1.0F);
            if (++ticks > APPROACH_LIMIT) {
                tackle.lost("it could not reach the bait");
                tackle.onLine.letGo(0.15D);
                tackle.to(TackleState.WAIT);
                return;
            }
            if (!circling) {
                double distance = mouth.distanceTo(hook);
                fish.swimTo(hook, null, distance > 3.0D ? 0.13D : 0.07D);
                if (distance < 1.0D) {
                    circling = true;
                    circleTicks = 10 + tackle.randomSource().nextInt(20);
                    circleAngle = (float) Mth.atan2(mouth.z - hook.z, mouth.x - hook.x);
                    circleTurn = tackle.randomSource().nextBoolean() ? 1.0F : -1.0F;
                }
                return;
            }
            circleAngle += 0.07F * circleTurn;
            fish.swimTo(hook.add(Mth.cos(circleAngle) * 0.7D, -0.1D, Mth.sin(circleAngle) * 0.7D), null, 0.04D);
            if (--circleTicks > 0) {
                return;
            }
            Catch.TurnAway away = tackle.onLine.wary ? tackle.onLine.turnAway() : Catch.TurnAway.NONE;
            if (away != Catch.TurnAway.NONE) {
                tackle.onLine.letGo(away == Catch.TurnAway.SHY ? SHY_DART : CALM_OFF);
                tackle.lost("turned away from the bait, " + away);
                tackle.onLine.lureTicks = tackle.onLine.halfWait();
                tackle.level().broadcastEntityEvent(tackle, TackleEntity.GONE_EVENT);
                tackle.to(TackleState.WAIT);
            } else {
                tackle.to(TackleState.NIBBLE);
            }
        }
    }

    /** The fish tries the bait: one or two nibbles, each a twitch of the float, then the take. A click now strikes. */
    static final class Nibble implements TackleState.Behaviour {
        int left;
        private int pause;

        @Override
        public void enter(TackleEntity tackle) {
            left = 1 + tackle.randomSource().nextInt(Catch.MAX_NIBBLES);
            pause = 4 + tackle.randomSource().nextInt(7);
        }

        @Override
        public void tick(TackleEntity tackle) {
            if (tackle.struckEarly() || !atBait(tackle) || !WaterStates.ride(tackle, Vec3.ZERO, 0.6D)) {
                return;
            }
            LiveFish fish = tackle.onLine.fish;
            if (fish != null) {
                hover(tackle, fish, pause <= 3);
            }
            if (--pause > 0) {
                return;
            }
            if (left > 0) {
                left--;
                tackle.water.kick(NIBBLE_TUG * tackle.stats().nibbleDip());
                tackle.level().broadcastEntityEvent(tackle, TackleEntity.NIBBLE_EVENT);
                pause = left > 0 ? 6 + tackle.randomSource().nextInt(7) : 5 + tackle.randomSource().nextInt(6);
            } else {
                tackle.to(TackleState.TAKE);
            }
        }

        /** The fish hangs by the bait facing it, and darts in to peck it just as the float twitches. */
        private static void hover(TackleEntity tackle, LiveFish fish, boolean pecking) {
            Vec3 hook = tackle.hookPoint();
            Vec3 mouth = LiveFish.mouth(fish.entity(), 1.0F);
            Vec3 side = new Vec3(mouth.x - hook.x, 0.0D, mouth.z - hook.z);
            side = side.lengthSqr() < 1.0E-4D ? new Vec3(1.0D, 0.0D, 0.0D) : side.normalize();
            fish.swimTo(hook.add(side.scale(pecking ? 0.0D : 0.4D)), hook, pecking ? 0.1D : 0.03D);
        }
    }

    /**
     * The take: the fish swims slowly off with the bait in its mouth and drags the float under on the leader, and the strike window
     * (the hook's own) is open. Left too long, it lets go: a swirl, the float pops back up, and the wait starts again.
     */
    static final class Take implements TackleState.Behaviour {
        int left;
        private float heading;

        @Override
        public void enter(TackleEntity tackle) {
            left = tackle.onLine.strikeWindow() + (tackle.hands.active() ? HAND_LATE : 0);
            tackle.setTension(0.55F);
            if (tackle.onLine.fish != null) {
                tackle.setFlags(TackleEntity.HOLDS);
            }
            Player angler = tackle.angler();
            heading = angler == null ? tackle.randomSource().nextFloat() * Mth.TWO_PI : tackle.onLine.awayFrom(angler);
        }

        @Override
        public void tick(TackleEntity tackle) {
            if (!atBait(tackle)) {
                return;
            }
            LiveFish fish = tackle.onLine.fish;
            if (fish != null) {
                heading += (float) tackle.randomSource().triangle(0.0D, 0.06D);
                Vec3 at = fish.position();
                double vx = Mth.cos(heading) * 0.04D;
                double vz = Mth.sin(heading) * 0.04D;
                if (!WaterSurface.open(tackle.level(), at.x + vx * 6.0D, at.y + 0.1D, at.z + vz * 6.0D)) {
                    heading += Mth.HALF_PI;
                    vx = 0.0D;
                    vz = 0.0D;
                }
                double vy = Clamp.clamp((tackle.hookPoint().y - 0.3D - at.y) * 0.1D, -0.03D, 0.03D);
                fish.swimFacing(new Vec3(vx, vy, vz), Mth.cos(heading), Mth.sin(heading), 4.0F);
                tackle.water.drag(tackle, LiveFish.mouth(fish.entity(), 1.0F), tackle.tension());
            } else {
                // Bitten unseen: the float goes under where it is.
                tackle.water.tick(tackle, Vec3.ZERO, 0.6D, -UNSEEN_UNDER);
            }
            if (--left <= 0) {
                tackle.level().broadcastEntityEvent(tackle, TackleEntity.GONE_EVENT);
                tackle.lost("no strike while it took");
                tackle.tell(Hints.MISSED);
                tackle.onLine.restart();
            }
        }

        @Override
        public void exit(TackleEntity tackle) {
            tackle.setTension(0.0F);
        }
    }

    /**
     * The hook catches on something: the float dips and leans and stays so until the line is pulled. A snag never slips free:
     * junk and treasure are as easy to bring in as vanilla's, the next pull brings them.
     */
    static final class Snag implements TackleState.Behaviour {
        @Override
        public void enter(TackleEntity tackle) {
            tackle.setTilt(SNAG_TILT);
            tackle.water.kick(SNAG_DIP * 0.6D);
        }

        @Override
        public void tick(TackleEntity tackle) {
            if (atBait(tackle)) {
                tackle.water.tick(tackle, Vec3.ZERO, 0.6D, SNAG_DIP);
            }
        }

        @Override
        public void exit(TackleEntity tackle) {
            tackle.setTilt(0.0F);
        }
    }

    /**
     * Whether what is at the bait is still there: the fish alive, the float in the water (out of it a second, the bite is over).
     * False after it ended the bite.
     */
    private static boolean atBait(TackleEntity tackle) {
        if (tackle.onLine.fish != null && !tackle.onLine.fish.alive()) {
            tackle.onLine.restart();
            return false;
        }
        if (WaterSurface.water(tackle.level(), tackle.blockPosition()) || WaterSurface.water(tackle.level(), tackle.blockPosition().below())) {
            tackle.onLine.outOfWater = 0;
        } else if (++tackle.onLine.outOfWater > OUT_LIMIT) {
            tackle.lost("the float was out of the water");
            tackle.onLine.restart();
            return false;
        }
        return true;
    }
}
