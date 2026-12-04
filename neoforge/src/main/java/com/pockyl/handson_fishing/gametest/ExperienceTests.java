package com.pockyl.handson_fishing.gametest;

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
import com.pockyl.handson_fishing.angler.LevelGates;
import com.pockyl.handson_fishing.compat.Aquaculture;

import java.util.List;

import static com.pockyl.handson_fishing.gametest.FightTests.check;

/**
 * Experience: the same kind pays less each time and recovers with the days, a record pays in full, a new kind and a new place pay
 * extra; a level wants kinds, places, stars and giants in the journal, and experience past a mark waits at its gate.
 */
@GameTestHolder(HandsOnFishing.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ExperienceTests {
    private static final long DAY = 24000L;

    private ExperienceTests() {
    }

    /** The tenth carp in a row pays about a tenth of the first; a day later a catch is forgiven; a record pays in full. */
    @GameTest(template = "pool", timeoutTicks = 20)
    public static void tenthCarpPaysATenth(GameTestHelper helper) {
        Player player = Anglers.onBank(helper, false);
        AnglerProgress progress = AnglerProgress.of(player);
        Item carp = Anglers.kind("carp", Items.SALMON);
        int base = AnglerProgress.baseXp(4, 5);
        AnglerProgress.Landed first = progress.add(carp, 30.0D, 4, 5, 0.0D, true, 0L);
        check(helper, first.xp() == base + AnglerProgress.NEW_KIND_XP + AnglerProgress.NEW_PLACE_XP && first.newPlace(),
                "the first carp: in full, a new kind, a new place: " + first);
        AnglerProgress.Landed last = first;
        for (int i = 2; i <= 10; i++) {
            last = progress.add(carp, 10.0D, 4, 5, 0.0D, true, 0L);
        }
        check(helper, Math.abs(last.freshness() - Math.pow(0.8D, 9)) < 1.0E-6D && last.xp() <= Math.ceil(base * 0.14D),
                "the tenth pays about a tenth: " + last);
        double tired = progress.fatigue(carp, 0L);
        check(helper, Math.abs(progress.fatigue(carp, DAY) - (tired - 1.0D)) < 1.0E-6D, "a day forgives one catch");
        AnglerProgress.Landed record = progress.add(carp, 35.0D, 4, 5, 0.0D, true, 0L);
        check(helper, record.newBest() && record.freshness() == 1.0D && record.xp() == base, "a record pays in full: " + record);
        AnglerProgress.Landed giant = progress.add(carp, 400.0D, 5, 5, 7.0D, true, 0L);
        check(helper, giant.xp() == AnglerProgress.baseXp(5, 5) + AnglerProgress.giantXp(7.0D)
                && AnglerProgress.giantXp(7.0D) == 90 && AnglerProgress.giantXp(10.0D) == 130, "a monster pays its own part: " + giant);
        helper.succeed();
    }

    /**
     * Experience past a mark waits at the gate: the level rises only when the journal has the kinds it wants. Aquaculture's pack
     * (registered only with it, {@link AquacultureTests}): vanilla's four kinds want none until level 4.
     */
    static void experienceWaitsAtGate(GameTestHelper helper) {
        Player player = Anglers.onBank(helper, false);
        AnglerProgress progress = AnglerProgress.of(player);
        List<Item> kinds = FishGuide.gateKinds();
        progress.add(kinds.get(0), 1.0D, 1, 1, 0.0D, true, 0L);
        progress.setXp(AnglerProgress.xpFor(4));
        check(helper, AnglerProgress.level(progress.xp()) == 4 && progress.level() == 1, "one kind: level 1 at level 4's experience");
        List<LevelGates.Need> needs = LevelGates.missing(progress, 2);
        check(helper, needs.size() == 1 && needs.get(0).what().equals("kinds") && needs.get(0).more() == 1, "level 2 wants a kind: " + needs);
        for (Item kind : kinds.subList(1, 4)) {
            progress.add(kind, 1.0D, 1, 1, 0.0D, true, 0L);
        }
        progress.setXp(AnglerProgress.xpFor(4));
        // Four kinds caught, all of one place (vanilla's): level 3 opens, level 4 wants a second place.
        check(helper, progress.level() == 3, "four kinds of one place: level 3, got " + progress.level());
        check(helper, LevelGates.missing(progress, 4).stream().anyMatch(need -> need.what().equals("habitats")),
                "level 4 wants another place");
        helper.succeed();
    }

    /** A pack without jungle fish (vanilla's alone too) can still reach the top level; with Aquaculture's, the jungle is wanted. */
    @GameTest(template = "pool", timeoutTicks = 20)
    public static void packWithoutJungleReachesTop(GameTestHelper helper) {
        Player player = Anglers.onBank(helper, false);
        AnglerProgress progress = AnglerProgress.of(player);
        List<Item> all = FishGuide.gateKinds();
        List<Item> noJungle = all.stream().filter(kind -> FishGuide.habitat(kind) != FishGuide.Habitat.JUNGLE).toList();
        for (Item kind : noJungle) {
            progress.add(kind, 10.0D, 4, 3, 0.0D, true, 0L);
        }
        for (int i = 0; i < 3; i++) {
            progress.add(noJungle.get(0), 20.0D + i, 5, 5, 3.0D, true, 0L);
        }
        for (int level = 2; level <= AnglerProgress.MAX_LEVEL; level++) {
            List<LevelGates.Need> needs = LevelGates.missing(progress, level, noJungle);
            check(helper, needs.isEmpty(), "level " + level + " without the jungle wants " + needs);
        }
        List<LevelGates.Need> top = LevelGates.missing(progress, AnglerProgress.MAX_LEVEL, all);
        if (!Aquaculture.loaded()) {
            check(helper, top.isEmpty(), "vanilla's fish alone reach the top: " + top);
            helper.succeed();
            return;
        }
        check(helper, top.size() == 1 && top.get(0).what().equals("habitats") && top.get(0).habitats().equals(List.of(FishGuide.Habitat.JUNGLE)),
                "with the jungle fish in the pack the jungle is wanted: " + top);
        helper.succeed();
    }
}
