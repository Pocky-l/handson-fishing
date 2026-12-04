package com.pockyl.handson_fishing.gametest;

import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import com.pockyl.handson_fishing.angler.FishGuide;
import com.pockyl.handson_fishing.angler.FishTraits;
import com.pockyl.handson_fishing.compat.Aquaculture;

import java.util.List;

import static com.pockyl.handson_fishing.gametest.FightTests.check;

/**
 * The journal's book of fish: every fish our rod catches in this pack, whichever mod adds it (vanilla's four alone, Aquaculture's),
 * each with its water. Runs in every game-test run; the parts about Aquaculture only where it is installed.
 */
@PrefixGameTestTemplate(false)
public final class JournalTests {
    private JournalTests() {
    }

    /** The book lists the pack's fish: vanilla's four alone, more with each fishing mod, lava fish too; never a fish of the void. */
    @GameTest(template = "empty")
    public static void bookListsEveryFishOfThePack(GameTestHelper helper) {
        List<Item> kinds = FishGuide.kinds();
        check(helper, kinds.containsAll(FishGuide.gateKinds()), "vanilla's and Aquaculture's kinds are in the book: " + kinds);
        for (Item kind : kinds) {
            check(helper, FishGuide.gateKind(kind) || FishTraits.of(kind) != null, "another mod's listed kind is a fish we weigh: " + kind);
        }
        if (!Aquaculture.loaded()) {
            check(helper, kinds.equals(List.of(Items.COD, Items.SALMON, Items.PUFFERFISH, Items.TROPICAL_FISH)),
                    "alone the book is vanilla's four fish: " + kinds);
        }
        helper.succeed();
    }
}
