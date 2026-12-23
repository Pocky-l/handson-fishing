package com.pockyl.handson_fishing.tackle;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import com.pockyl.handson_fishing.HandsOnFishing;

/** The cast out of the water: on the rod, in the air, on land, and a bare hook going down. */
final class CastStates {
    /** A bare hook in water: blocks a tick it sinks at most, how quickly it gets there, what is kept of its way along. */
    private static final double SINK_SPEED = 0.06D;
    private static final double SINK_EASE = 0.25D;
    private static final double DRIFT = 0.8D;
    /** A pole's float this slow on its line after this many ticks of flight hangs there: the line does not reach the water. */
    private static final double STILL_SPEED = 0.01D;
    private static final int HANG_FROM = 10;
    /**
     * A cloud float that has met nothing by the end of its line, or after this many ticks of flight, hangs in the air where it is,
     * when there is nothing under it for this many blocks; over ground or water nearer than that it comes down as any float.
     */
    private static final int CLOUD_HANG = 40;
    private static final int CLOUD_DROP = 6;
    /** Ticks a rig lifted out by a rod in a tracked hand is kept out of the water it leaves. */
    private static final int OFF_THE_WATER = 6;
    /** How it swings on its line: the share of its speed kept a tick, its top speed, and the most the line pulls it, blocks a tick. */
    private static final double SWINGS_ON = 0.96D;
    private static final double MOST_SWING = 0.9D;
    private static final double MOST_PULL = 0.8D;
    /** Ticks after which a pole's rig lying by the angler is taken for in. */
    private static final int LIES = 30;

    private CastStates() {
    }

    /** The swing back: the float rides with the angler, then leaves with the forward stroke; held use keeps it back, charging. */
    static final class WindUp implements TackleState.Behaviour {
        @Override
        public void tick(TackleEntity tackle) {
            Player angler = tackle.angler();
            if (angler == null) {
                return;
            }
            if (Cast.charging(angler) && tackle.tickCount + 1 >= tackle.windUp) {
                // Held: the rod stays drawn back; it leaves a tick after the button is let go.
                tackle.windUp = tackle.tickCount + 2;
            }
            if (tackle.tickCount < tackle.windUp) {
                Vec3 start = Cast.start(angler);
                tackle.setPos(start.x, start.y, start.z);
                return;
            }
            Cast.launch(tackle, angler);
        }
    }

    /** On the cast's curve until it meets the water (the float comes down on it, a bare hook goes under) or a block. */
    static final class Flight implements TackleState.Behaviour {
        @Override
        public void tick(TackleEntity tackle) {
            CastFlight flight = tackle.flight();
            if (flight == null) {
                tackle.to(TackleState.GROUND);
                return;
            }
            boolean wasOut = flight.runOut();
            Vec3 from = flight.step();
            if (!wasOut && flight.runOut()) {
                lineRunOut(tackle);
            }
            CastFlight.Hit hit = flight.hit(tackle.level(), tackle, from);
            if (hit == null) {
                Vec3 at = flight.position();
                tackle.setPos(at.x, at.y, at.z);
                if (tackle.cloud() && (flight.runOut() || flight.age() >= CLOUD_HANG)
                        && WaterSurface.overDrop(tackle.level(), at, CLOUD_DROP)) {
                    // Out over a drop the cloud holds the line's end up: the air there is fished.
                    tackle.hover();
                    return;
                }
                if (flight.age() > TackleEntity.FLIGHT_LIMIT || tackle.pole() && flight.age() > HANG_FROM
                        && flight.velocity().lengthSqr() < STILL_SPEED * STILL_SPEED) {
                    // Come to hang on a pole's line short of the water, or flown too long: from here it hangs or falls as any
                    // float out of the water, until a use takes it back.
                    tackle.setDeltaMovement(flight.velocity());
                    tackle.to(TackleState.GROUND);
                    noDrop(tackle);
                }
                return;
            }
            Vec3 velocity = flight.velocity();
            Vec3 down = Cast.landing(hit, velocity);
            tackle.setPos(down.x, down.y, down.z);
            if (hit.water() && WaterSurface.onLava(tackle.level(), BlockPos.containing(hit.at().add(0.0D, -0.05D, 0.0D)))
                    && !LavaRoll.fishes(tackle)) {
                // Lava without a lava-proof hook: it hisses and the line comes in.
                LavaRoll.refuse(tackle);
                return;
            }
            if (!hit.water()) {
                tackle.setDeltaMovement(hit.top() ? Vec3.ZERO : new Vec3(0.0D, Math.min(0.0D, velocity.y), 0.0D));
                tackle.to(TackleState.GROUND);
                noDrop(tackle);
            } else if (tackle.floats()) {
                // The float plunges a little and slides on a touch before it lies still.
                tackle.water.kick(velocity.y * 0.2D);
                tackle.water.push(velocity.scale(0.3D));
                tackle.to(TackleState.SETTLE);
            } else if (tackle.spoon()) {
                // The spoon goes in with a plop and flutters down.
                tackle.setPos(down.x, down.y - 0.1D, down.z);
                tackle.to(TackleState.SPOON);
            } else {
                tackle.setDeltaMovement(velocity.multiply(0.3D, 0.2D, 0.3D));
                tackle.to(TackleState.SINK);
            }
        }
    }

    /**
     * A cloud float (or Tide's void hook) came down on land, or hangs short on a pole's line: it hangs in the air only out over a
     * drop, and the angler is told so, or the hook that fishes the void would seem to do nothing.
     */
    private static void noDrop(TackleEntity tackle) {
        Player angler = tackle.angler();
        if (tackle.cloud() && angler != null) {
            angler.displayClientMessage(Component.translatable("message." + HandsOnFishing.MOD_ID + ".air_drop", CLOUD_DROP), true);
        }
    }

    /** The line came to its end in the air: the reel's ratchet catches it with a click, a pole's line twangs taut. */
    private static void lineRunOut(TackleEntity tackle) {
        Player angler = tackle.angler();
        if (angler == null) {
            return;
        }
        tackle.level().playSound(null, angler.getX(), angler.getY(), angler.getZ(), SoundEvents.TRIPWIRE_CLICK_OFF, SoundSource.NEUTRAL,
                tackle.pole() ? 0.15F : 0.3F, tackle.pole() ? 1.4F : 1.8F);
    }

    /** On land or falling to it, as vanilla's hook: it lies there a minute, and drops into water below. */
    static final class Ground implements TackleState.Behaviour {
        @Override
        public void enter(TackleEntity tackle) {
            // Off its cloud (reeled to its edge, or the air there filled in): it falls as any float.
            tackle.fall();
        }

        @Override
        public void tick(TackleEntity tackle) {
            Vec3 tip = tackle.rodTip();
            if ((tip == null || tackle.stateTicks > OFF_THE_WATER) && WaterSurface.water(tackle.level(), tackle.blockPosition())) {
                if (WaterSurface.lava(tackle.level(), tackle.blockPosition()) && !LavaRoll.fishes(tackle)) {
                    LavaRoll.refuse(tackle);
                    return;
                }
                tackle.to(tackle.floats() ? TackleState.SETTLE : tackle.spoon() ? TackleState.SPOON : TackleState.SINK);
                return;
            }
            if (tackle.crankedIn()) {
                return;
            }
            if (tip != null) {
                hangFrom(tackle, tip);
                return;
            }
            Vec3 motion = tackle.getDeltaMovement();
            if (!tackle.onGround()) {
                motion = motion.add(0.0D, -0.03D, 0.0D);
            }
            tackle.move(MoverType.SELF, motion);
            motion = tackle.onGround() || tackle.horizontalCollision ? Vec3.ZERO : motion.scale(0.92D);
            tackle.setDeltaMovement(motion);
            hangOnLine(tackle);
            if (tackle.onGround() && tackle.stateTicks > TackleEntity.GROUND_LIFE) {
                tackle.discard();
            }
        }
    }

    /**
     * Out of the water on the line of a rod in a tracked hand: a weight on a string. It falls and swings, the hand lifts, drags and
     * throws it about, lowered over water it is back in it. A raised rod that has brought it to the angler has the line in.
     */
    private static void hangFrom(TackleEntity tackle, Vec3 tip) {
        Vec3 from = tackle.position();
        Vec3 motion = tackle.getDeltaMovement().add(0.0D, -0.04D, 0.0D);
        if (tackle.onGround()) {
            motion = motion.multiply(0.5D, 1.0D, 0.5D);
        }
        tackle.move(MoverType.SELF, motion);
        boolean lies = tackle.onGround();
        Vec3 out = tackle.position().subtract(tip);
        double line = tackle.lineLength(tip);
        if (out.length() > line) {
            tackle.move(MoverType.SELF, out.normalize().scale(Math.max(line - out.length(), -MOST_PULL)));
        }
        // What it really moved by, the string's pull in it: so it swings on.
        Vec3 moved = tackle.position().subtract(from);
        tackle.setDeltaMovement(moved.length() > MOST_SWING ? moved.normalize().scale(MOST_SWING) : moved.scale(SWINGS_ON));
        Player angler = tackle.angler();
        boolean lain = lies && tackle.stateTicks > LIES && angler != null
                && tackle.position().subtract(angler.position()).horizontalDistance() <= TackleEntity.COMES_TO_HAND;
        if (tackle.pole() && tackle.stateTicks > OFF_THE_WATER && (lain || tackle.toHand(tip))) {
            tackle.lineOut();
        } else if (lies && tackle.stateTicks > TackleEntity.GROUND_LIFE) {
            tackle.discard();
        }
    }

    /** Without a float nothing holds the hook up: it sinks slowly to the bottom and lies there; nothing bites it. */
    static final class Sink implements TackleState.Behaviour {
        @Override
        public void tick(TackleEntity tackle) {
            if (tackle.crankedIn()) {
                return;
            }
            Vec3 tip = tackle.pole() ? tackle.rodTip() : null;
            if (tip != null && tackle.stateTicks > OFF_THE_WATER && (tackle.position().distanceTo(tip) - tackle.poleLine() > 0.4D
                    || tackle.onGround() && !WaterSurface.water(tackle.level(), tackle.blockPosition()))) {
                // A bare hook on a pole raised: out it comes.
                tackle.liftedOut(tip);
                return;
            }
            Vec3 motion = tackle.getDeltaMovement();
            tackle.setDeltaMovement(motion.x * DRIFT, Mth.lerp(SINK_EASE, motion.y, -SINK_SPEED), motion.z * DRIFT);
            tackle.move(MoverType.SELF, tackle.getDeltaMovement());
            hangOnLine(tackle);
        }
    }

    /** A pole's line, or that of any rod in a tracked hand, holds what hangs on it: never further from the tip, moved along it, never through a block. */
    private static void hangOnLine(TackleEntity tackle) {
        Player angler = tackle.angler();
        Vec3 held = tackle.rodTip();
        if (!tackle.pole() && held == null || angler == null) {
            return;
        }
        Vec3 tip = held == null ? tackle.poleTip(angler) : held;
        double line = held == null ? tackle.poleLine() : tackle.lineLength(tip);
        Vec3 out = tackle.position().subtract(tip);
        double distance = out.length();
        if (distance <= line) {
            return;
        }
        Vec3 along = out.scale(1.0D / distance);
        tackle.move(MoverType.SELF, along.scale(line - distance));
        Vec3 motion = tackle.getDeltaMovement();
        double away = motion.dot(along);
        if (away > 0.0D) {
            tackle.setDeltaMovement(motion.subtract(along.scale(away)));
        }
    }
}
