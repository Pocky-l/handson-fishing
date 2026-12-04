package com.pockyl.handson_fishing.gametest;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.angler.AnglerProgress;
import com.pockyl.handson_fishing.angler.Catches;
import com.pockyl.handson_fishing.compat.Aquaculture;
import com.pockyl.handson_fishing.look.RodMaterial;
import com.pockyl.handson_fishing.rod.TackleStats;
import com.pockyl.handson_fishing.tackle.CatchRoll;

import java.util.ArrayList;
import java.util.List;

import static com.pockyl.handson_fishing.gametest.FightTests.check;

/**
 * Sizes by stage: a heavy fish looks heavy (the lightest of a kind 0.6x, the heaviest 1.8x), the first levels meet nothing over
 * the usual size, giants come from level 7 with a pity count, grow to twelve blocks only in deep water, and a monster six
 * blocks long is held only by the strongest rods.
 */
@GameTestHolder(HandsOnFishing.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SizeTests {
    private SizeTests() {
    }

    /** The curve: 0.6 for the lightest, 1 for the middle of the range, 1.8 for the heaviest, rising all along, turned back exactly. */
    @GameTest(template = "pool", timeoutTicks = 20)
    public static void sizeReadsAsWeight(GameTestHelper helper) {
        Item cod = Items.COD;
        double min = Catches.minWeight(cod);
        double max = Catches.maxWeight(cod);
        check(helper, near(Catches.scale(cod, min), Catches.SMALLEST) && near(Catches.scale(cod, (min + max) / 2.0D), 1.0F)
                && near(Catches.scale(cod, max), Catches.LARGEST), "0.6, 1 and 1.8 along the range");
        float before = 0.0F;
        for (double weight = min; weight < max * 4.0D; weight += max / 50.0D) {
            float scale = Catches.scale(cod, weight);
            check(helper, scale > before && Math.abs(Catches.weightAt(cod, scale) - weight) < 0.01D, "rising and turned back at " + weight);
            before = scale;
        }
        check(helper, Catches.scale(cod, 186.0D) > 1.5F, "a 186 lb cod looks big: " + Catches.scale(cod, 186.0D));
        helper.succeed();
    }

    /** A new angler never meets a fish over its kind's usual size, however strong the rod's trophy lean. */
    @GameTest(template = "pool", timeoutTicks = 20)
    public static void startNeverOverUsual(GameTestHelper helper) {
        Player player = Anglers.onBank(helper, false);
        TackleStats stats = TackleStats.of(Anglers.rod(RodMaterial.NEPTUNIUM, true, true));
        RandomSource random = RandomSource.create(7L);
        List<Item> kinds = new ArrayList<>(List.of(Items.COD, Items.SALMON, Items.PUFFERFISH, Items.TROPICAL_FISH));
        if (Aquaculture.loaded()) {
            for (String name : new String[] {"atlantic_cod", "carp", "tuna", "perch", "arapaima"}) {
                kinds.add(Anglers.item("aquaculture", name));
            }
        }
        for (Item item : kinds) {
            String kind = item.toString();
            for (int i = 0; i < 300; i++) {
                double weight = CatchRoll.weigh(item, stats, player, Double.NaN, 1.0D, random);
                check(helper, Catches.scale(item, weight) <= 1.0001F, "a level 1 " + kind + " of " + weight + " lb");
            }
        }
        helper.succeed();
    }

    /** Giants from level 7 (3%); thirty catches without one and the next fish is a giant. */
    @GameTest(template = "pool", timeoutTicks = 40)
    public static void giantPity(GameTestHelper helper) {
        check(helper, AnglerProgress.giantChance(AnglerProgress.GIANT_LEVEL - 1, 3) == 0.0D
                && AnglerProgress.giantChance(AnglerProgress.GIANT_LEVEL, 0) == 0.03D
                && AnglerProgress.giantChance(AnglerProgress.MAX_LEVEL, 2) == 0.16D, "3% at 7, 15% at the top, half a percent a point");
        ServerPlayer player = (ServerPlayer) Anglers.onBank(helper, true);
        AnglerProgress progress = AnglerProgress.of(player);
        progress.setXp(AnglerProgress.xpFor(AnglerProgress.GIANT_LEVEL));
        progress.passGates(AnglerProgress.GIANT_LEVEL);
        Item cod = Items.COD;
        for (int i = 0; i < AnglerProgress.GIANT_PITY; i++) {
            progress.add(cod, 60.0D, 1, 4, false);
        }
        progress.setXp(AnglerProgress.xpFor(AnglerProgress.GIANT_LEVEL));
        TackleStats stats = TackleStats.of(Anglers.rod(RodMaterial.NEPTUNIUM, true, true));
        double weight = CatchRoll.weigh(cod, stats, player, Double.NaN, 1.0D, RandomSource.create(3L));
        check(helper, weight > Catches.maxWeight(cod), "after thirty catches the next is a giant: " + weight + " lb");
        progress.add(cod, weight, 5, 5, true);
        check(helper, AnglerProgress.of(player).sinceGiant() == 0, "a giant starts the count again");
        helper.getLevel().getServer().getPlayerList().remove(player);
        helper.succeed();
    }

    /** Giants grow to twelve blocks with a lifetime of experience, but never longer than 3 blocks in water under 5 deep. */
    @GameTest(template = "pool", timeoutTicks = 20)
    public static void giantsWantDeepWater(GameTestHelper helper) {
        check(helper, AnglerProgress.giantLength(AnglerProgress.xpFor(AnglerProgress.GIANT_LEVEL)) == AnglerProgress.GIANT_FIRST_LENGTH
                && AnglerProgress.giantLength(AnglerProgress.xpFor(AnglerProgress.MAX_LEVEL)) == AnglerProgress.GIANT_TOP_LENGTH
                && AnglerProgress.giantLength(AnglerProgress.GIANT_XP_MONSTER) == AnglerProgress.GIANT_MONSTER_LENGTH
                && AnglerProgress.giantLength(AnglerProgress.GIANT_XP_FULL) == AnglerProgress.GIANT_LONGEST, "1.5, 3, 6, 12 blocks");
        Item cod = Items.COD;
        TackleStats stats = TackleStats.of(Anglers.rod(RodMaterial.NEPTUNIUM, true, true));
        RandomSource random = RandomSource.create(11L);
        double longestShallow = 0.0D;
        double longestOcean = 0.0D;
        for (int i = 0; i < 3000; i++) {
            longestShallow = Math.max(longestShallow, CatchRoll.length(cod, CatchRoll.weigh(cod, stats, null, 4.0D, 1.0D, random)));
            longestOcean = Math.max(longestOcean, CatchRoll.length(cod, CatchRoll.weigh(cod, stats, null, 8.5D, 1.0D, random)));
        }
        check(helper, longestShallow <= 3.0001D && longestOcean > 6.0D, "in 4 blocks of water at most " + longestShallow
                + ", in the ocean up to " + longestOcean);
        helper.succeed();
    }

    /** A monster six blocks long is power 6: a diamond rod (strength 4) always loses it, a neptunium one holds it. */
    @GameTest(template = "pool", timeoutTicks = 20)
    public static void monsterWantsStrongestRod(GameTestHelper helper) {
        Item cod = Items.COD;
        double monster = Catches.weightAt(cod, 6.5D / (CatchRoll.length(cod, Catches.weightAt(cod, 1.0D))));
        check(helper, CatchRoll.power(cod, monster) == CatchRoll.MONSTER && CatchRoll.power(cod, Catches.maxWeight(cod)) == 5,
                "six blocks long is a monster: " + CatchRoll.length(cod, monster));
        TackleStats diamond = TackleStats.of(Anglers.rod(RodMaterial.DIAMOND, true, true));
        TackleStats neptunium = TackleStats.of(Anglers.rod(RodMaterial.NEPTUNIUM, true, true));
        check(helper, diamond.strength() == 4 && diamond.tooStrong(CatchRoll.MONSTER) == 1.0F && diamond.tooStrong(5) == 0.0F,
                "strength 4 holds any fish but monsters");
        check(helper, neptunium.tooStrong(CatchRoll.MONSTER) == 0.0F && neptunium.holdsUpTo() == CatchRoll.MONSTER, "strength 5 holds monsters");
        helper.succeed();
    }

    private static boolean near(float value, float expected) {
        return Math.abs(value - expected) < 1.0E-4F;
    }
}
