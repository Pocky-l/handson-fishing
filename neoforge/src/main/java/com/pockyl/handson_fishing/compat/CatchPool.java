package com.pockyl.handson_fishing.compat;

import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * The fish another mod would give for one spot, each with its weight: read once per bite (its conditions, chances and baits are
 * the same for every roll of that bite) and picked from as often as the roll asks. A spoon's bite rolls up to sixteen times.
 */
public final class CatchPool {
    public static final CatchPool NONE = new CatchPool(List.of(), List.of(), 0.0D);

    private final List<Supplier<ItemStack>> results;
    private final List<Double> weights;
    private final double total;

    private CatchPool(List<Supplier<ItemStack>> results, List<Double> weights, double total) {
        this.results = results;
        this.weights = weights;
        this.total = total;
    }

    /** Whether the pool has no fish. */
    public boolean isEmpty() {
        return total <= 0.0D;
    }

    /** One fish by weight, made as it is picked; empty when the pool has none. */
    public ItemStack pick(RandomSource random) {
        if (total <= 0.0D) {
            return ItemStack.EMPTY;
        }
        double pick = random.nextDouble() * total;
        for (int i = 0; i < results.size(); i++) {
            pick -= weights.get(i);
            if (pick <= 0.0D) {
                return results.get(i).get();
            }
        }
        return ItemStack.EMPTY;
    }

    public static final class Builder {
        private final List<Supplier<ItemStack>> results = new ArrayList<>();
        private final List<Double> weights = new ArrayList<>();
        private double total;

        /** A fish of this weight; entries of no weight are left out. */
        public Builder add(double weight, Supplier<ItemStack> result) {
            if (weight > 0.0D) {
                results.add(result);
                weights.add(weight);
                total += weight;
            }
            return this;
        }

        public CatchPool build() {
            return total > 0.0D ? new CatchPool(List.copyOf(results), List.copyOf(weights), total) : NONE;
        }
    }
}
