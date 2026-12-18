package com.pockyl.handson_fishing.gametest;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.angler.AnglerProgress;
import com.pockyl.handson_fishing.angler.FishGuide;
import com.pockyl.handson_fishing.angler.FishTraits;
import com.pockyl.handson_fishing.angler.LevelGates;
import com.pockyl.handson_fishing.compat.Aquaculture;
import com.pockyl.handson_fishing.compat.Starcatcher;
import com.pockyl.handson_fishing.compat.Tide;

import java.util.List;
import java.util.function.LongPredicate;

import static com.pockyl.handson_fishing.gametest.FightTests.check;

/**
 * The journal's book of fish: every fish our rod catches in this pack, whichever mod adds it (vanilla's four alone, Aquaculture's,
 * Tide's and Starcatcher's of the water), each with its water and, from Tide's and Starcatcher's data, the hours and weather it
 * wants. Runs in every game-test run; the parts about a mod only where it is installed.
 */
@GameTestHolder(HandsOnFishing.MOD_ID)
@PrefixGameTestTemplate(false)
public final class JournalTests {
    private JournalTests() {
    }

    /** The book lists the pack's fish: vanilla's four alone, more with each fishing mod, lava fish and fish of the void too. */
    @GameTest(template = "empty")
    public static void bookListsEveryFishOfThePack(GameTestHelper helper) {
        List<Item> kinds = FishGuide.kinds();
        check(helper, kinds.containsAll(FishGuide.gateKinds()), "vanilla's and Aquaculture's kinds are in the book: " + kinds);
        for (Item kind : kinds) {
            check(helper, FishGuide.gateKind(kind) || FishTraits.of(kind) != null, "another mod's listed kind is a fish we weigh: " + kind);
        }
        if (!Aquaculture.loaded() && !Tide.loaded() && !Starcatcher.loaded()) {
            check(helper, kinds.equals(List.of(Items.COD, Items.SALMON, Items.PUFFERFISH, Items.TROPICAL_FISH)),
                    "alone the book is vanilla's four fish: " + kinds);
        }
        if (Tide.loaded()) {
            long tide = kinds.stream().filter(kind -> namespace(kind).equals(Tide.MOD_ID)).count();
            check(helper, tide >= 50, "Tide's fish of the water are in the book: " + tide);
            Item trout = Anglers.item(Tide.MOD_ID, "rainbow_trout");
            FishGuide.Entry entry = FishGuide.entry(trout);
            check(helper, FishGuide.listed(trout) && entry.habitat() == FishGuide.Habitat.FRESH
                    && entry.places().contains("journal.info.location.freshwater"), "a rainbow trout lives in fresh water, in Tide's words: " + entry);
            Item mackerel = Anglers.item(Tide.MOD_ID, "magma_mackerel");
            check(helper, FishGuide.listed(mackerel) && FishGuide.habitat(mackerel) == FishGuide.Habitat.LAVA,
                    "Tide's lava fish are in the book, of lava: " + FishGuide.entry(mackerel));
            Item enderfin = Anglers.item(Tide.MOD_ID, "enderfin");
            check(helper, FishGuide.listed(enderfin) && FishGuide.habitat(enderfin) == FishGuide.Habitat.VOID,
                    "Tide's void fish are in the book, of sky and void (its void hook fishes them): " + FishGuide.entry(enderfin));
            check(helper, kinds.stream().anyMatch(kind -> FishGuide.entry(kind).when().contains("night")),
                    "some of Tide's fish come at night");
        }
        if (Starcatcher.loaded()) {
            long theirs = kinds.stream().filter(kind -> namespace(kind).equals(Starcatcher.MOD_ID)).count();
            check(helper, theirs >= 50, "Starcatcher's fish of the water are in the book: " + theirs);
            Item voidfin = Anglers.item(Starcatcher.MOD_ID, "voidfin");
            check(helper, FishGuide.listed(voidfin) && FishGuide.habitat(voidfin) == FishGuide.Habitat.VOID,
                    "Starcatcher's fish of the air are in the book, of sky and void (its cloud bobber fishes them): " + FishGuide.entry(voidfin));
            check(helper, kinds.stream().filter(kind -> namespace(kind).equals(Starcatcher.MOD_ID))
                    .allMatch(kind -> FishGuide.habitat(kind) != FishGuide.Habitat.LAVA || Starcatcher.weights(kind) != null),
                    "its lava fish in the book are fish it weighs");
            FishGuide.Entry carp = FishGuide.entry(Anglers.item(Starcatcher.MOD_ID, "sun_seeking_carp"));
            check(helper, carp.when().contains("noon"), "a sun-seeking carp comes around noon: " + carp);
            check(helper, kinds.stream().anyMatch(kind -> FishGuide.entry(kind).habitat() == FishGuide.Habitat.UNDERGROUND),
                    "some of Starcatcher's fish live in caves");
        }
        helper.succeed();
    }

    /**
     * A caught fish of Tide's or Starcatcher's is in the book with its record, and counts toward the level as a kind at its own
     * water: the gates stay measured by vanilla's and Aquaculture's kinds.
     */
    @GameTest(template = "pool", timeoutTicks = 20)
    public static void caughtModFishIsInTheBook(GameTestHelper helper) {
        if (!Tide.loaded() && !Starcatcher.loaded()) {
            helper.succeed();
            return;
        }
        String mod = Tide.loaded() ? Tide.MOD_ID : Starcatcher.MOD_ID;
        Item kind = FishGuide.kinds().stream().filter(item -> namespace(item).equals(mod)).findFirst().orElseThrow();
        Player player = Anglers.onBank(helper, false);
        AnglerProgress progress = AnglerProgress.of(player);
        List<Item> vanilla = List.of(Items.COD, Items.SALMON, Items.PUFFERFISH, Items.TROPICAL_FISH);
        check(helper, LevelGates.missing(progress, 4, vanilla).stream().anyMatch(need -> need.what().equals("kinds")),
                "level 4 wants a kind before any is caught");
        progress.add(kind, 2.5D, 3, 1, 0.0D, true, 0L);
        check(helper, FishGuide.listed(kind) && progress.kindsOf(FishGuide.kinds()) == 1, "the caught " + kind + " is counted in the book");
        check(helper, progress.record(kind) != null && progress.record(kind).best() == 2.5D && progress.record(kind).stars() == 3,
                "its best catch is kept for its page");
        check(helper, LevelGates.missing(progress, 4, vanilla).stream().noneMatch(need -> need.what().equals("kinds")),
                "it counts as a kind toward the level");
        check(helper, LevelGates.missing(progress, 2).isEmpty(), "level 2 is open with it");
        progress.reset();
        helper.succeed();
    }

    /** Other mods' words for a place map onto our waters, and their hours onto one word. */
    @GameTest(template = "empty")
    public static void placesAndHoursReadAsOurs(GameTestHelper helper) {
        check(helper, FishGuide.habitatOf("journal.info.location.saltwater_warm SALTWATER") == FishGuide.Habitat.SEA, "warm oceans: sea");
        check(helper, FishGuide.habitatOf("#starcatcher:is_frozen_ocean") == FishGuide.Habitat.COLD_SEA, "frozen ocean: cold sea");
        check(helper, FishGuide.habitatOf("minecraft:lush_caves") == FishGuide.Habitat.UNDERGROUND, "lush caves: caves");
        check(helper, FishGuide.habitatOf("#starcatcher:is_cold_lake gui.guide.lakes gui.guide.elevation.surface") == FishGuide.Habitat.FRESH,
                "a cold lake: fresh water");
        check(helper, FishGuide.habitatOf("journal.info.location.jungle FRESHWATER") == FishGuide.Habitat.JUNGLE, "jungle");
        check(helper, FishGuide.habitatOf("") == FishGuide.Habitat.ANY, "nothing said: any water");
        check(helper, FishGuide.habitatOf("journal.info.location.lava LAVA") == FishGuide.Habitat.LAVA, "Tide's lava");
        check(helper, FishGuide.habitatOf("journal.info.location.void VOID") == FishGuide.Habitat.VOID, "Tide's void");
        check(helper, FishGuide.habitatOf(" void #minecraft:is_end") == FishGuide.Habitat.VOID, "Starcatcher's air");
        check(helper, "night".equals(FishGuide.hoursOf(between(12700, 24000))), "Starcatcher's night");
        check(helper, "day".equals(FishGuide.hoursOf(between(0, 12700))), "Starcatcher's day");
        check(helper, "midnight".equals(FishGuide.hoursOf(between(16500, 19500))), "Starcatcher's midnight");
        check(helper, "noon".equals(FishGuide.hoursOf(between(4500, 7500))), "Starcatcher's noon");
        LongPredicate twilight = tick -> tick >= 22000 || tick <= 3000 || tick >= 11000 && tick <= 17000;
        check(helper, "twilight".equals(FishGuide.hoursOf(twilight)), "Tide's dawn and dusk");
        check(helper, "night".equals(FishGuide.hoursOf(tick -> tick <= 1000 || tick >= 12000)), "Tide's evening and night");
        check(helper, FishGuide.hoursOf(tick -> true) == null, "any hour: no word");
        check(helper, "full_moon".equals(FishGuide.moonOf(List.of(0))) && "moons".equals(FishGuide.moonOf(List.of(1, 7))), "moons");
        helper.succeed();
    }

    private static LongPredicate between(long min, long max) {
        return tick -> tick >= min && tick <= max;
    }

    private static String namespace(Item kind) {
        return BuiltInRegistries.ITEM.getKey(kind).getNamespace();
    }
}
