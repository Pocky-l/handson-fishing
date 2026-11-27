package com.pockyl.handson_fishing.fabric;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;

import com.pockyl.handson_fishing.gametest.FishingTests;

/** {@link FishingTests} on Fabric: they run when the game starts with {@code -Dfabric-api.gametest}. */
public final class FabricFishingTests implements FabricGameTest {
    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    public void modLoads(GameTestHelper helper) {
        FishingTests.modLoads(helper);
    }
}
