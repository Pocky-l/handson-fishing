package com.pockyl.handson_fishing.gametest;

import net.minecraft.gametest.framework.GameTestHelper;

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

    /**
     * Another mod may leave an unmodifiable trade list in the villagers' trade event (a server that would not start): the
     * fisherman's rod is still sold as ours, through a copy.
     */
    @GameTest(template = "empty")
    public static void tradesSurviveAnUnmodifiableList(GameTestHelper helper) {
        net.minecraft.world.entity.npc.villager.VillagerTrades.ItemListing rodTrade = (level, trader, random) -> new net.minecraft.world.item.trading.MerchantOffer(new net.minecraft.world.item.trading.ItemCost(net.minecraft.world.item.Items.EMERALD, 3), new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.FISHING_ROD), 3, 10, 0.2F);
        it.unimi.dsi.fastutil.ints.Int2ObjectMap<java.util.List<net.minecraft.world.entity.npc.villager.VillagerTrades.ItemListing>> trades = new it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap<>();
        trades.put(1, java.util.List.of(rodTrade));
        com.pockyl.handson_fishing.loot.RetiredRodsTrades.onVillagerTrades(new net.neoforged.neoforge.event.village.VillagerTradesEvent(trades, net.minecraft.world.entity.npc.villager.VillagerProfession.FISHERMAN, helper.getLevel().registryAccess()));
        net.minecraft.world.item.trading.MerchantOffer offer = trades.get(1).get(0).getOffer(helper.getLevel(), null, helper.getLevel().getRandom());
        helper.assertTrue(offer != null && offer.getResult().is(com.pockyl.handson_fishing.registry.FishingItems.ROD.get()),
                "the fisherman's rod trade sells our rod");
        helper.succeed();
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
    public static void retiredRodsInTrades(GameTestHelper helper) {
        StickTests.retiredRodsInTrades(helper);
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
