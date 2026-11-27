package com.pockyl.handson_fishing.gametest;

import net.minecraft.gametest.framework.GameTestHelper;

import com.pockyl.handson_fishing.HandsOnFishing;

/** The game tests, shared by both loaders: {@code ModGameTests} runs them on Forge, {@code FabricFishingTests} on Fabric. */
public final class FishingTests {
    private FishingTests() {
    }

    /** The mod starts next to Diegesis, which it needs. */
    public static void modLoads(GameTestHelper helper) {
        if (!HandsOnFishing.has("diegesis")) {
            helper.fail("Diegesis is not loaded");
        }
        helper.succeed();
    }
}
