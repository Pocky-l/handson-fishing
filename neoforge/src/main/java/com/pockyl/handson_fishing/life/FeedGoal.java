package com.pockyl.handson_fishing.life;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.tackle.LiveFish;

import java.util.EnumSet;

/**
 * A fish comes to food floating on the water: it swims up under it, hangs there nose up among the others, each in its own place
 * round it, and darts up to nip at it now and then, the piece bobbing at each nip, until a nip takes the last crumb.
 */
final class FeedGoal extends Goal {
    /** How far a fish notices food, blocks. */
    private static final double REACH = 12.0D;
    private static final double COME = 0.09D;
    private static final int COME_MOST = 220;
    /** How long it stays at one piece at most, ticks. */
    private static final int NIBBLE_MOST = 260;
    /** Ticks between nips (and up to this many more), the length of one nip, and how far up it darts. */
    private static final int NIP_EVERY = 10;
    private static final int NIP_MORE = 14;
    private static final int NIP = 5;
    private static final double NIP_UP = 0.16D;
    /** The chance one nip takes a crumb (one of the stack). */
    private static final float BITE = 0.3F;
    private static final float TILT = 28.0F;

    private enum Phase { COME, NIBBLE, DONE }

    private final AbstractFish fish;
    @Nullable
    private ItemEntity food;
    private Phase phase = Phase.DONE;
    private float around;
    private int ticks;
    private int nextNip;

    FeedGoal(AbstractFish fish) {
        this.fish = fish;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        if (!Feed.any() || !(fish.level() instanceof ServerLevel level) || !FishMind.free(fish) || !fish.isInWater()
                || FishMind.of(fish).startled(level.getGameTime())) {
            return false;
        }
        ItemEntity item = Feed.nearest(level, fish.position(), REACH);
        if (item == null || Double.isNaN(surface(item)) || !LiveFish.waterBetween(level, middle(), spot(item))) {
            return false;
        }
        food = item;
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        return phase != Phase.DONE && food != null && !food.isRemoved() && food.isInWater() && FishMind.free(fish) && fish.isInWater()
                && !FishMind.of(fish).startled(fish.level().getGameTime());
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        Feed.join(food);
        // Its own place round the piece, so a crowd of them ring it.
        around = fish.getRandom().nextFloat() * 360.0F;
        phase = Phase.COME;
        ticks = 0;
    }

    @Override
    public void tick() {
        ticks++;
        if (food == null) {
            return;
        }
        Vec3 spot = spot(food);
        if (phase == Phase.COME) {
            Vec3 off = spot.subtract(fish.position());
            double distance = off.length();
            if (distance < 0.3D + fish.getBbWidth() * 0.5D) {
                phase = Phase.NIBBLE;
                ticks = 0;
                nextNip = 4 + fish.getRandom().nextInt(NIP_MORE);
            } else if (ticks > COME_MOST) {
                phase = Phase.DONE;
            } else {
                Swim.glide(fish, off.scale(Math.min(COME, distance) / distance), 10.0F);
            }
            return;
        }
        if (phase == Phase.NIBBLE) {
            nibble(spot);
        }
    }

    private void nibble(Vec3 spot) {
        int nip = ticks - nextNip;
        double lift = 0.0D;
        if (nip >= 0 && nip < NIP) {
            lift = NIP_UP * Mth.sin(nip / (float) NIP * Mth.PI);
            if (nip == NIP / 2) {
                bite();
                if (food == null || food.isRemoved()) {
                    phase = Phase.DONE;
                    return;
                }
            }
        } else if (nip >= NIP) {
            nextNip = ticks + NIP_EVERY + fish.getRandom().nextInt(NIP_MORE);
        }
        // Held under the piece as it drifts, facing it.
        Vec3 off = spot.add(0.0D, lift, 0.0D).subtract(fish.position());
        double length = off.length();
        Vec3 step = length > 0.12D ? off.scale(0.12D / length) : off;
        Swim.step(fish, step.multiply(0.5D, 1.0D, 0.5D), 0.0F);
        Vec3 to = food.position().subtract(fish.position());
        if (to.horizontalDistanceSqr() > 1.0E-4D) {
            Swim.face(fish, Swim.yawOf(to), 8.0F);
        }
        FishMind.tilt(fish, -TILT - (float) (lift / NIP_UP) * 12.0F);
        if (ticks > NIBBLE_MOST) {
            phase = Phase.DONE;
        }
    }

    private void bite() {
        ServerLevel level = (ServerLevel) fish.level();
        double surface = surface(food);
        if (!Double.isNaN(surface) && Budget.surface(level)) {
            Cues.nip(level, food.position(), surface, Swim.size(fish));
        }
        // The piece bobs at the nip.
        food.setDeltaMovement(food.getDeltaMovement().add((fish.getRandom().nextDouble() - 0.5D) * 0.04D, 0.04D,
                (fish.getRandom().nextDouble() - 0.5D) * 0.04D));
        if (fish.getRandom().nextFloat() < BITE) {
            Feed.eat(food);
            FishMind.of(fish).lastFed = level.getGameTime();
        }
    }

    /** Where it hangs to nip at {@code item}: just under the surface, a little off to its own side of it. */
    private Vec3 spot(ItemEntity item) {
        double surface = surface(item);
        double top = Double.isNaN(surface) ? item.getY() : surface;
        Vec3 side = Swim.ahead(around).scale(0.25D + fish.getBbWidth() * 0.6D);
        return new Vec3(item.getX() + side.x, top - fish.getBbHeight() - 0.12D, item.getZ() + side.z);
    }

    private double surface(ItemEntity item) {
        return Swim.surface(item.level(), item.position().subtract(0.0D, 0.15D, 0.0D), 2);
    }

    private Vec3 middle() {
        return fish.position().add(0.0D, fish.getBbHeight() * 0.5D, 0.0D);
    }

    @Override
    public void stop() {
        if (food != null) {
            Feed.leave(food);
        }
        food = null;
        phase = Phase.DONE;
        FishMind.tilt(fish, 0.0F);
    }
}
