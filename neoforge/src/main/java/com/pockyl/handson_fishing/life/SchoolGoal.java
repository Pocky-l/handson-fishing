package com.pockyl.handson_fishing.life;

import com.pockyl.handson_fishing.port.Clamp;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/**
 * A follower keeps its place in the school: it goes with the leader's own way and closes on its place, faster the further it is,
 * and once there turns as the leader turns. A lone fish looks for a school of its kind (or another lone one) now and then.
 */
final class SchoolGoal extends Goal {
    /** How fast a follower closes on its place at most, blocks a tick. */
    private static final double CATCH_UP = 0.22D;
    /** Nearer its place than this, a follower simply turns with the leader. */
    private static final double THERE = 0.35D;
    /** Ticks between a lone fish's looks for a school. */
    private static final int LOOK = 30;
    /** Ticks a follower may make no way toward a far place before it swims round by the path finder. */
    private static final int STUCK = 20;

    private final AbstractFish fish;
    private Vec3 leaderWas = Vec3.ZERO;
    private double best;
    private int stuck;

    SchoolGoal(AbstractFish fish) {
        this.fish = fish;
        setFlags(EnumSet.of(Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        FishMind mind = FishMind.of(fish);
        long now = fish.level().getGameTime();
        if (!FishMind.free(fish) || mind.startled(now)) {
            return false;
        }
        if (mind.school == null && now >= mind.nextJoin) {
            mind.nextJoin = now + LOOK + fish.getRandom().nextInt(LOOK);
            School.join(fish);
        }
        return following(mind);
    }

    @Override
    public boolean canContinueToUse() {
        FishMind mind = FishMind.of(fish);
        return FishMind.free(fish) && !mind.startled(fish.level().getGameTime()) && following(mind);
    }

    private boolean following(FishMind mind) {
        School school = mind.school;
        return school != null && school.keeps(fish) && school.leader() != fish;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        School school = FishMind.of(fish).school;
        leaderWas = school != null && school.size() > 0 ? school.leader().position() : fish.position();
        best = Double.MAX_VALUE;
        stuck = 0;
    }

    /** {@code step}, but never up out of the water: only a leap takes a fish out. */
    private Vec3 inWater(Vec3 step) {
        Vec3 top = fish.position().add(step).add(0.0D, fish.getBbHeight(), 0.0D);
        return step.y > 0.0D && !Swim.water(fish.level(), top) ? new Vec3(step.x, 0.0D, step.z) : step;
    }

    @Override
    public void tick() {
        School school = FishMind.of(fish).school;
        // The goal ticks between two looks (canContinueToUse): the school may have broken up since the last one.
        if (school == null || !school.has(fish) || school.size() < 2) {
            return;
        }
        AbstractFish leader = school.leader();
        Vec3 leaderWay = leader.position().subtract(leaderWas);
        leaderWas = leader.position();
        if (!leader.isInWater()) {
            // The leader leaps: the school waits in the water below.
            Swim.step(fish, Vec3.ZERO, 0.0F);
            return;
        }
        if (leaderWay.lengthSqr() > 0.25D) {
            // The leader was moved, not swum (a teleport): no way to copy.
            leaderWay = Vec3.ZERO;
        }
        Vec3 place = school.place(fish);
        Vec3 off = place.subtract(fish.position());
        double distance = off.length();
        if (distance > 3.0D && stuck > STUCK) {
            if (fish.getNavigation().isDone()) {
                fish.getNavigation().moveTo(place.x, place.y, place.z, 1.6D);
            }
            if (distance < best - 0.5D) {
                best = distance;
                stuck = 0;
            }
            return;
        }
        if (distance < best - 0.05D) {
            best = distance;
            stuck = 0;
        } else {
            stuck++;
        }
        Vec3 close = distance < 1.0E-4D ? Vec3.ZERO : off.scale(School.catchUp(distance, CATCH_UP) / distance);
        Vec3 step = inWater(leaderWay.add(close));
        if (distance < THERE) {
            Swim.step(fish, inWater(leaderWay.add(off.scale(0.2D))), 0.0F);
            Swim.face(fish, leader.getYRot(), 8.0F);
            best = distance;
            stuck = 0;
        } else {
            Swim.step(fish, step, Clamp.clamp((float) distance * 6.0F, 6.0F, 20.0F));
        }
    }
}
