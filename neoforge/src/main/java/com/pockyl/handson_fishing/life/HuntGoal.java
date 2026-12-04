package com.pockyl.handson_fishing.life;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.entity.animal.fish.WaterAnimal;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.tackle.LiveFish;

import java.util.EnumSet;

/**
 * A predator hunts a school of a smaller kind (by {@link FishMind#size}): it steals up slowly, then dashes into it; the school bursts
 * apart and now and then one of them leaps clear of the water. Nothing is eaten: the lake keeps its fish for the anglers.
 */
final class HuntGoal extends Goal {
    /** On average a predator hunts once in this many ticks at an activity of 1. */
    private static final int EVERY = 3000;
    /** How far it notices a school, blocks; how near it steals before the dash. */
    private static final double NOTICE = 14.0D;
    private static final double DASH_FROM = 5.0D;
    private static final int STALK_MOST = 160;
    private static final double DASH = 0.45D;
    private static final int DASH_MOST = 16;
    private static final int GLIDE = 12;
    /** The chance one fish of the school leaps away from the strike. */
    private static final float LEAP_CHANCE = 0.45F;

    private enum Phase { STALK, DASH, GLIDE, DONE }

    /** A fish, or a big swimmer of the {@code lively} tag that is no {@link AbstractFish}. */
    private final WaterAnimal fish;
    private Phase phase = Phase.DONE;
    @Nullable
    private School prey;
    private Vec3 dashWay = Vec3.ZERO;
    private int ticks;

    HuntGoal(WaterAnimal fish) {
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
        if (!mind.wantHunt && (now < mind.nextHunt || fish.getRandom().nextFloat() >= Activity.of(level) * Attention.pace(fish) / reducedTickDelay(EVERY))) {
            return false;
        }
        if (!Attention.shows(fish, false)) {
            return false;
        }
        prey = prey(level);
        return prey != null;
    }

    /** The nearest school of a smaller kind it can reach by water. */
    @Nullable
    private School prey(ServerLevel level) {
        FishMind mind = FishMind.of(fish);
        School nearest = null;
        double best = Double.MAX_VALUE;
        AABB around = fish.getBoundingBox().inflate(NOTICE);
        for (AbstractFish other : level.getEntitiesOfClass(AbstractFish.class, around,
                one -> FishMind.has(one) && FishMind.of(one).size < mind.size && FishMind.kind(one) != mind.kind)) {
            School school = FishMind.of(other).school;
            double distance = other.distanceToSqr(fish);
            if (school != null && school.size() >= 2 && distance < best
                    && LiveFish.waterBetween(level, fish.position(), other.position())) {
                nearest = school;
                best = distance;
            }
        }
        return nearest;
    }

    @Override
    public boolean canContinueToUse() {
        return phase != Phase.DONE && FishMind.free(fish) && fish.isInWater();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        phase = Phase.STALK;
        ticks = 0;
    }

    @Override
    public void tick() {
        ticks++;
        School school = prey;
        switch (phase) {
            case STALK -> {
                if (school == null || school.size() < 2 || ticks > STALK_MOST) {
                    phase = Phase.DONE;
                    return;
                }
                Vec3 middle = school.middle();
                if (fish.position().distanceTo(middle) <= DASH_FROM) {
                    next(Phase.DASH);
                    dashWay = middle.subtract(fish.position()).normalize();
                } else if (ticks % 10 == 1) {
                    fish.getNavigation().moveTo(middle.x, middle.y, middle.z, 0.8D);
                }
            }
            case DASH -> dash(school);
            case GLIDE -> {
                double speed = DASH * (1.0D - (double) ticks / GLIDE) + 0.05D;
                Swim.glide(fish, dashWay.scale(speed), 10.0F);
                if (ticks >= GLIDE) {
                    phase = Phase.DONE;
                }
            }
            case DONE -> {
            }
        }
    }

    private void dash(@Nullable School school) {
        if (school == null || school.size() < 2) {
            next(Phase.GLIDE);
            return;
        }
        Vec3 off = school.middle().subtract(fish.position());
        if (off.lengthSqr() > 1.0E-4D) {
            // Aimed afresh each tick, but turning only as fast as a fish can, and going the way it faces.
            Vec3 want = off.normalize();
            Swim.face(fish, Swim.yawOf(off), 30.0F);
            dashWay = Swim.ahead(fish.getYRot()).scale(Math.sqrt(1.0D - want.y * want.y)).add(0.0D, want.y, 0.0D);
        }
        Swim.glide(fish, dashWay.scale(DASH), 0.0F);
        AbstractFish nearest = school.nearest(fish.position());
        double reach = 1.2D + fish.getBbWidth() * 0.5D;
        if (nearest != null && nearest.distanceToSqr(fish) <= reach * reach || ticks > DASH_MOST) {
            strike((ServerLevel) fish.level(), school);
            next(Phase.GLIDE);
        }
    }

    private void strike(ServerLevel level, School school) {
        long now = level.getGameTime();
        Vec3 at = fish.position();
        AbstractFish leaper = null;
        double highest = Double.NEGATIVE_INFINITY;
        if (fish.getRandom().nextFloat() < LEAP_CHANCE) {
            for (AbstractFish member : school.members()) {
                if (member.getY() > highest) {
                    highest = member.getY();
                    leaper = member;
                }
            }
        }
        school.burst(at, now + 18);
        if (leaper != null) {
            // It leaps instead of darting.
            FishMind mind = FishMind.of(leaper);
            mind.startledUntil = 0L;
            mind.wantLeap = true;
            mind.leapFrom = at;
        }
        double surface = Swim.surface(level, Swim.mouth(fish), 2);
        if (!Double.isNaN(surface)) {
            Cues.strike(level, Swim.mouth(fish), surface, Swim.size(fish));
        }
        FishMind.of(fish).lastHunt = now;
    }

    private void next(Phase phase) {
        this.phase = phase;
        ticks = 0;
    }

    @Override
    public void stop() {
        FishMind mind = FishMind.of(fish);
        mind.wantHunt = false;
        mind.nextHunt = fish.level().getGameTime() + 2400 + fish.getRandom().nextInt(3600);
        fish.getNavigation().stop();
        phase = Phase.DONE;
        prey = null;
        FishMind.tilt(fish, 0.0F);
    }
}
