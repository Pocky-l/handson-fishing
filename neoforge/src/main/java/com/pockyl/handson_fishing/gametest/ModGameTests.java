package com.pockyl.handson_fishing.gametest;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.pockyl.handson_fishing.HandsOnFishing;

/** The mod's game tests on Forge. */
@GameTestHolder(HandsOnFishing.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ModGameTests {
    private ModGameTests() {
    }

    @GameTest(template = "empty")
    public static void modLoads(GameTestHelper helper) {
        FishingTests.modLoads(helper);
    }

    @GameTest(template = "empty")
    public static void everySceneIsRead(GameTestHelper helper) {
        RodTests.everySceneIsRead(helper);
    }

    @GameTest(template = "empty")
    public static void punchyLeavesTheRodToTheGame(GameTestHelper helper) {
        RodTests.punchyLeavesTheRodToTheGame(helper);
    }

    @GameTest(template = "empty")
    public static void dyeRamps(GameTestHelper helper) {
        FishingTests.dyeRamps(helper);
    }

    @GameTest(template = "empty")
    public static void recipes(GameTestHelper helper) {
        StickTests.recipes(helper);
    }

    @GameTest(template = "empty")
    public static void installMaterial(GameTestHelper helper) {
        StickTests.installMaterial(helper);
    }

    @GameTest(template = "empty")
    public static void craftBlank(GameTestHelper helper) {
        StickTests.craftBlank(helper);
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void bareHookSinks(GameTestHelper helper) {
        StickTests.bareHookSinks(helper);
    }

    @GameTest(template = "empty")
    public static void castNeedsReelAndLine(GameTestHelper helper) {
        StickTests.castNeedsReelAndLine(helper);
    }

    @GameTest(template = "empty")
    public static void rodKeepsItsTackle(GameTestHelper helper) {
        StickTests.rodKeepsItsTackle(helper);
    }

    @GameTest(template = "empty")
    public static void retiredRodsInLoot(GameTestHelper helper) {
        StickTests.retiredRodsInLoot(helper);
    }

    @GameTest(template = "empty")
    public static void sceneSlots(GameTestHelper helper) {
        StickTests.sceneSlots(helper);
    }

    @GameTest(template = "empty")
    public static void tackleOnTheRod(GameTestHelper helper) {
        TackleTests.tackleOnTheRod(helper);
    }

    @GameTest(template = "empty")
    public static void tackleRecipes(GameTestHelper helper) {
        TackleTests.tackleRecipes(helper);
    }

    @GameTest(template = "empty")
    public static void statsFromParts(GameTestHelper helper) {
        BalanceTests.statsFromParts(helper);
    }

    @GameTest(template = "empty")
    public static void bigFishNeedStrongRods(GameTestHelper helper) {
        BalanceTests.bigFishNeedStrongRods(helper);
    }

    @GameTest(template = "empty")
    public static void weakRodMeetsFishItHolds(GameTestHelper helper) {
        BalanceTests.weakRodMeetsFishItHolds(helper);
    }

    @GameTest(template = "empty")
    public static void comfortAndTrophies(GameTestHelper helper) {
        BalanceTests.comfortAndTrophies(helper);
    }

    @GameTest(template = "empty")
    public static void rodsNeverWear(GameTestHelper helper) {
        AnglerTests.rodsNeverWear(helper);
    }

    @GameTest(template = "empty")
    public static void catchStarsAndSize(GameTestHelper helper) {
        AnglerTests.catchStarsAndSize(helper);
    }

    @GameTest(template = "empty")
    public static void anglerLevels(GameTestHelper helper) {
        AnglerTests.levels(helper);
    }

    @GameTest(template = "pool")
    public static void anglerCommand(GameTestHelper helper) {
        AnglerTests.command(helper);
    }
}
