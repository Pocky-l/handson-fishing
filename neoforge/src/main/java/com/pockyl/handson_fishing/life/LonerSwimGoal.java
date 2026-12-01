package com.pockyl.handson_fishing.life;

import net.minecraft.world.entity.ai.behavior.BehaviorUtils;
import net.minecraft.world.entity.ai.goal.RandomSwimmingGoal;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** A loner wanders alone, slower than a school and less often, and keeps to the lower half of the water. */
final class LonerSwimGoal extends RandomSwimmingGoal {
    private static final double SPEED = 0.7D;
    private static final int INTERVAL = 60;
    /** How far down it looks for the bottom under a place, blocks. */
    private static final int DEPTH = 8;

    LonerSwimGoal(AbstractFish fish) {
        super(fish, SPEED, INTERVAL);
    }

    @Override
    @Nullable
    protected Vec3 getPosition() {
        Vec3 place = BehaviorUtils.getRandomSwimmablePos(mob, 10, 7);
        if (place == null) {
            return null;
        }
        double floor = Swim.floor(mob.level(), place, DEPTH);
        if (Double.isNaN(floor)) {
            return place;
        }
        // Somewhere between the bottom and halfway up to where it would have gone.
        double low = floor + 0.4D;
        double deeper = low + (place.y - low) * mob.getRandom().nextDouble() * 0.5D;
        return new Vec3(place.x, Math.max(low, Math.min(place.y, deeper)), place.z);
    }
}
