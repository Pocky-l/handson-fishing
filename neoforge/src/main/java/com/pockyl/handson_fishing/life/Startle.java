package com.pockyl.handson_fishing.life;

import com.pockyl.handson_fishing.port.Clamp;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;

/**
 * A fright: a swimmer close by, a float or a predator splashing in among them. Every fish it reaches darts off away from it, each
 * at its own slant, fast at first and slowing, for about a second; a school is reached as one, so it bursts apart, and then gathers
 * again round its leader.
 */
public final class Startle extends Goal {
    /** Fastest at the start, slowest at the end of the dart, blocks a tick. */
    private static final double FAST = 0.42D;
    private static final double SLOW = 0.1D;
    /** A fish darted lately is not darted again so soon (ticks from the last start): the fright wears off before the next. */
    private static final int CALM = 50;
    /** How far apart the fish of one school scatter, degrees off straight away either side. */
    private static final float SPREAD = 50.0F;

    private final AbstractFish fish;
    private Vec3 away = Vec3.ZERO;
    private long from;
    private int bumps;

    Startle(AbstractFish fish) {
        this.fish = fish;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    /** Frightens every living fish within {@code radius} of {@code from} (and the schools they swim in), except {@code spare}. */
    public static void at(ServerLevel level, Vec3 from, double radius, int ticks, @Nullable AbstractFish spare) {
        long until = level.getGameTime() + ticks;
        AABB around = new AABB(from, from).inflate(radius);
        for (AbstractFish fish : level.getEntitiesOfClass(AbstractFish.class, around,
                one -> one != spare && FishMind.has(one) && one.distanceToSqr(from) <= radius * radius)) {
            School school = FishMind.of(fish).school;
            if (school != null && school.has(fish)) {
                school.burst(from, until);
            } else {
                one(fish, from, until);
            }
        }
    }

    /** Frightens one fish until {@code until}, unless it was frightened just now. */
    static void one(AbstractFish fish, Vec3 from, long until) {
        FishMind mind = FishMind.of(fish);
        long now = fish.level().getGameTime();
        // The calm counts from a real fright: a fish never startled (a world's first ticks) can be.
        if (!FishMind.free(fish) || mind.startled(now) || mind.lastStartle > 0L && now - mind.lastStartle < CALM) {
            return;
        }
        mind.startledUntil = until + fish.getRandom().nextInt(8);
        mind.startledFrom = from;
        mind.startleTurn = (fish.getRandom().nextFloat() * 2.0F - 1.0F) * SPREAD;
        mind.lastStartle = now;
    }

    @Override
    public boolean canUse() {
        return FishMind.free(fish) && fish.isInWater() && FishMind.of(fish).startled(fish.level().getGameTime());
    }

    @Override
    public boolean canContinueToUse() {
        return canUse();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        FishMind mind = FishMind.of(fish);
        Vec3 off = fish.position().subtract(mind.startledFrom).multiply(1.0D, 0.0D, 1.0D);
        float yaw = off.lengthSqr() < 1.0E-4D ? fish.getRandom().nextFloat() * 360.0F : Swim.yawOf(off);
        away = Swim.ahead(yaw + mind.startleTurn);
        from = fish.level().getGameTime();
        bumps = 0;
    }

    @Override
    public void tick() {
        FishMind mind = FishMind.of(fish);
        long now = fish.level().getGameTime();
        float done = Clamp.clamp((float) (now - from) / Math.max(1L, mind.startledUntil - from), 0.0F, 1.0F);
        double speed = Mth.lerp(done * done, FAST, SLOW);
        if (fish.horizontalCollision && bumps < 4) {
            // A wall ahead: it swerves along it instead of pressing into it.
            bumps++;
            away = Swim.ahead(Swim.yawOf(away) + (bumps % 2 == 0 ? -80.0F : 80.0F));
        }
        // Down where the water lets it, never up out of it.
        double down = Swim.water(fish.level(), fish.position().add(away.scale(0.8D)).subtract(0.0D, 0.6D, 0.0D)) ? -0.25D : 0.0D;
        Vec3 way = away.add(0.0D, down, 0.0D).normalize().scale(speed);
        Swim.glide(fish, way, 40.0F);
    }

    @Override
    public void stop() {
        FishMind.tilt(fish, 0.0F);
    }
}
