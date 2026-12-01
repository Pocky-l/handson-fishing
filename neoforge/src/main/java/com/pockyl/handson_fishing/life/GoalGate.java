package com.pockyl.handson_fishing.life;

import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.animal.fish.AbstractFish;

import java.util.function.BooleanSupplier;

/** Puts a living fish's goal selector on its {@link Attention}: new goals are considered only when the fish thinks. */
public final class GoalGate {
    /** A goal selector that takes a gate (the mixin into vanilla's). */
    public interface Gated {
        void handson_fishing$gate(BooleanSupplier gate);
    }

    private GoalGate() {
    }

    static void put(AbstractFish fish) {
        GoalSelector goals = fish.goalSelector;
        if (goals instanceof Gated gated) {
            gated.handson_fishing$gate(() -> Attention.thinks(fish));
        }
    }
}
