package com.pockyl.handson_fishing.tackle;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;

/**
 * A fish darts away from a player swimming near it: a burst of speed for two seconds, away and down, at most once in five. Never
 * from a player on the bank or in a boat, so fish still come to the bait; a fish a tackle leads has no mind of its own then.
 */
public final class SwimmerPanicGoal extends Goal {
    /** How near a swimmer scares a fish, blocks. */
    private static final double NEAR = 4.0D;
    private static final double SPEED = 2.5D;
    private static final int BURST = 40;
    private static final int EVERY = 100;
    /** How far the fish flees, and how far up or down. */
    private static final int FLEE = 8;
    private static final int FLEE_HEIGHT = 4;

    private final AbstractFish fish;
    private long nextAt;
    private int left;

    public SwimmerPanicGoal(AbstractFish fish) {
        this.fish = fish;
        setFlags(EnumSet.of(Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        if (!fish.isInWater() || fish.level().getGameTime() < nextAt) {
            return false;
        }
        Player swimmer = swimmer();
        if (swimmer == null) {
            return false;
        }
        Vec3 away = DefaultRandomPos.getPosAway(fish, FLEE, FLEE_HEIGHT, swimmer.position());
        if (away == null) {
            return false;
        }
        // Down where the water lets it: a scared fish dives.
        BlockPos deeper = BlockPos.containing(away.x, away.y - 2.0D, away.z);
        double y = fish.level().getFluidState(deeper).is(FluidTags.WATER) ? away.y - 2.0D : away.y;
        nextAt = fish.level().getGameTime() + EVERY;
        return fish.getNavigation().moveTo(away.x, y, away.z, SPEED);
    }

    @Override
    public void start() {
        left = BURST;
    }

    @Override
    public boolean canContinueToUse() {
        return left > 0 && !fish.getNavigation().isDone();
    }

    @Override
    public void tick() {
        left--;
    }

    @Override
    public void stop() {
        fish.getNavigation().stop();
    }

    /** The nearest player in the water near the fish, not in a boat. */
    @Nullable
    private Player swimmer() {
        return fish.level().getNearestPlayer(fish.getX(), fish.getY(), fish.getZ(), NEAR,
                entity -> entity instanceof Player player && swimming(fish.level(), player));
    }

    /** In the water: its feet or body in it, not riding anything, not a spectator. */
    public static boolean swimming(Level level, Player player) {
        if (player.isPassenger() || player.isSpectator()) {
            return false;
        }
        return level.getFluidState(player.blockPosition()).is(FluidTags.WATER)
                || level.getFluidState(BlockPos.containing(player.getX(), player.getY() + 1.0D, player.getZ())).is(FluidTags.WATER);
    }
}
