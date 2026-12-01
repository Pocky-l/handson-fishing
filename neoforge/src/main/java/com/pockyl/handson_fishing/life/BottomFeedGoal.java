package com.pockyl.handson_fishing.life;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/**
 * A bottom feeder noses down to the bottom and grubs there: every peck stirs a puff of the bed's silt and sends a couple of
 * bubbles up, and the bubbles of the pecks before burst on the surface over it, the sign an angler looks for.
 */
final class BottomFeedGoal extends Goal {
    /** On average a bottom feeder feeds once in this many ticks at an activity of 1. */
    private static final int EVERY = 1100;
    /** How far down the bottom may be, blocks. */
    private static final int REACH = 6;
    private static final double DOWN = 0.05D;
    private static final int DOWN_MOST = 100;
    /** Pecks: how long it grubs, the ticks between pecks, and the ticks a peck pushes in. */
    private static final int FEED_LEAST = 70;
    private static final int FEED_MORE = 60;
    private static final int PECK_EVERY = 14;
    private static final int PECK = 3;
    /** Nose down into the bed while it grubs, degrees. */
    private static final float NOSE_DOWN = 40.0F;

    private enum Phase { DOWN, FEED, DONE }

    private final AbstractFish fish;
    private Phase phase = Phase.DONE;
    private Vec3 target = Vec3.ZERO;
    private double floor;
    private int ticks;
    private int feedFor;
    private int pecks;

    BottomFeedGoal(AbstractFish fish) {
        this.fish = fish;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        FishMind mind = FishMind.of(fish);
        long now = fish.level().getGameTime();
        if (!(fish.level() instanceof ServerLevel level) || !FishMind.free(fish) || !fish.isInWater() || mind.startled(now)) {
            return false;
        }
        if (!mind.wantFeed && (now < mind.nextFeed || fish.getRandom().nextFloat() >= Activity.of(level) * Attention.pace(fish) / reducedTickDelay(EVERY))) {
            return false;
        }
        if (!Attention.shows(fish, false)) {
            return false;
        }
        // A spot a little ahead, nosed into from above.
        Vec3 ahead = Swim.ahead(fish.getYRot()).scale(0.8D + fish.getRandom().nextDouble() * 0.8D);
        Vec3 spot = fish.position().add(ahead.x, fish.getBbHeight() * 0.5D, ahead.z);
        floor = Swim.water(level, spot) ? Swim.floor(level, spot, REACH) : Double.NaN;
        if (Double.isNaN(floor)) {
            spot = fish.position().add(0.0D, fish.getBbHeight() * 0.5D, 0.0D);
            floor = Swim.floor(level, spot, REACH);
        }
        if (Double.isNaN(floor)) {
            return false;
        }
        target = new Vec3(spot.x, floor + 0.05D, spot.z);
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        return phase != Phase.DONE && FishMind.free(fish) && fish.isInWater() && !FishMind.of(fish).startled(fish.level().getGameTime());
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        phase = Phase.DOWN;
        ticks = 0;
        pecks = 0;
        feedFor = FEED_LEAST + fish.getRandom().nextInt(FEED_MORE);
    }

    @Override
    public void tick() {
        ticks++;
        if (phase == Phase.DOWN) {
            Vec3 off = target.subtract(fish.position());
            double distance = off.length();
            if (distance < 0.1D || fish.onGround() || fish.verticalCollision && off.y < 0.0D) {
                phase = Phase.FEED;
                ticks = 0;
            } else if (ticks > DOWN_MOST) {
                phase = Phase.DONE;
            } else {
                Swim.glide(fish, off.scale(Math.min(DOWN, distance) / distance), 6.0F);
            }
            return;
        }
        if (phase != Phase.FEED) {
            return;
        }
        int inPeck = ticks % PECK_EVERY;
        if (inPeck == 0) {
            peck();
        }
        // Each peck pushes down and on a little, so it stays nosed into the bed; between them it hangs still.
        Vec3 push = inPeck < PECK ? Swim.ahead(fish.getYRot()).scale(0.02D).add(0.0D, -0.04D, 0.0D) : Vec3.ZERO;
        Swim.step(fish, push, 0.0F);
        FishMind.tilt(fish, NOSE_DOWN);
        if (ticks >= feedFor) {
            phase = Phase.DONE;
        }
    }

    private void peck() {
        ServerLevel level = (ServerLevel) fish.level();
        Vec3 mouth = Swim.mouth(fish);
        BlockState bed = Swim.bed(level, new Vec3(mouth.x, floor, mouth.z));
        Cues.peck(level, new Vec3(mouth.x, Math.max(floor + 0.05D, mouth.y - fish.getBbHeight() * 0.4D), mouth.z), floor, bed);
        // The bubbles of the last peck reach the surface now.
        if (pecks++ > 0) {
            double surface = Swim.surface(level, mouth, REACH + 2);
            if (!Double.isNaN(surface) && Budget.surface(level)) {
                Cues.bubblesUp(level, mouth.x, surface, mouth.z);
            }
        }
        FishMind.of(fish).lastFeed = level.getGameTime();
    }

    @Override
    public void stop() {
        FishMind mind = FishMind.of(fish);
        mind.wantFeed = false;
        mind.nextFeed = fish.level().getGameTime() + 600 + fish.getRandom().nextInt(900);
        phase = Phase.DONE;
        FishMind.tilt(fish, 0.0F);
    }
}
