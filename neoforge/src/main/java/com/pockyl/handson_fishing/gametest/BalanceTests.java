package com.pockyl.handson_fishing.gametest;

import com.teammetallurgy.aquaculture.item.AquaFishingRodItem;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import com.pockyl.handson_fishing.angler.Catches;
import com.pockyl.handson_fishing.angler.FishGuide;
import com.pockyl.handson_fishing.tackle.CatchRoll;
import com.pockyl.handson_fishing.tackle.FishFight;
import com.pockyl.handson_fishing.look.RodMaterial;
import com.pockyl.handson_fishing.registry.FishingItems;
import com.pockyl.handson_fishing.rod.RodData;
import com.pockyl.handson_fishing.rod.Stat;
import com.pockyl.handson_fishing.rod.TackleStats;
import com.pockyl.handson_fishing.station.RodSlots;

/** The tackle's stats: summed from the parts as the table gives them, and what they do in the bite and the fight. */
final class BalanceTests {
    private BalanceTests() {
    }

    /** A plain wooden rod is neutral but its blank's comfort; each part moves the stats it names, a pole has no drag of its own. */
    static void statsFromParts(GameTestHelper helper) {
        ItemStack rod = rod(RodMaterial.WOODEN, FishingItems.WOODEN_REEL.get());
        AquaFishingRodItem.getHandler(rod).setStackInSlot(RodSlots.LINE, new ItemStack(item("aquaculture", "fishing_line")));
        TackleStats plain = TackleStats.of(rod);
        check(helper, plain.strength() == 2 && plain.get(Stat.COMFORT) == Stat.NEUTRAL && plain.get(Stat.DRAG) == Stat.NEUTRAL
                && plain.get(Stat.CAST) == Stat.NEUTRAL && plain.luck() == 0 && plain.hasReel(), "a plain wooden rod");
        check(helper, plain.drag() == 1.0F && plain.retrieve() == 1.0D && plain.wary() == 0.1F && plain.bite() == 1.0F,
                "a plain rod fishes as before");

        TackleStats iron = TackleStats.withPart(rod, new ItemStack(FishingItems.IRON_REEL.get()));
        check(helper, iron != null && iron.get(Stat.DRAG) == 5 && Math.abs(iron.drag() - 1.3F) < 1.0E-4F && iron.get(Stat.COMFORT) == 2,
                "an iron reel: a heavy drag, less comfort");
        TackleStats silk = TackleStats.withPart(rod, new ItemStack(FishingItems.SILK_LINE.get()));
        check(helper, silk != null && silk.strength() == 1 && silk.get(Stat.BITE) == 4 && silk.bite() < 1.0F, "silk: quick bites, weak");
        TackleStats quill = TackleStats.withPart(rod, new ItemStack(FishingItems.QUILL_FLOAT.get()));
        check(helper, quill != null && quill.strikeBonus() == 8 && quill.nibbleDip() > 1.0F && quill.get(Stat.CAST) == 2,
                "a quill float: clear bites, a short cast");
        TackleStats gold = TackleStats.withPart(rod, new ItemStack(Items.GOLD_INGOT, 3));
        check(helper, gold != null && gold.get(Stat.COMFORT) == 5 && gold.strength() == 2, "gold ingots would make a soft golden blank");
        check(helper, TackleStats.withPart(rod, new ItemStack(Items.STICK)) == null, "a stick is no part");

        ItemStack pole = rod(RodMaterial.WOODEN, null);
        TackleStats poleStats = TackleStats.of(pole);
        check(helper, !poleStats.hasReel() && poleStats.strength() == 1 && poleStats.drag() == 1.0F && poleStats.get(Stat.COMFORT) == 4,
                "a pole: light, holds less, no drag");

        ItemStack best = rod(RodMaterial.NEPTUNIUM, FishingItems.NEPTUNIUM_REEL.get());
        AquaFishingRodItem.getHandler(best).setStackInSlot(RodSlots.LINE, new ItemStack(FishingItems.BRAIDED_LINE.get()));
        TackleStats strong = TackleStats.of(best);
        check(helper, strong.strength() == Stat.MAX && strong.holdsUpTo() == CatchRoll.MONSTER, "the strongest rod holds any fish, monsters too");

        // A ladder of blanks: wood the weakest in everything, diamond all gold and iron are but iron's weight, neptunium all of diamond.
        TackleStats wood = blank(RodMaterial.WOODEN);
        TackleStats goldBlank = blank(RodMaterial.GOLD);
        TackleStats ironBlank = blank(RodMaterial.IRON);
        TackleStats diamond = blank(RodMaterial.DIAMOND);
        TackleStats neptunium = blank(RodMaterial.NEPTUNIUM);
        for (Stat stat : Stat.values()) {
            check(helper, goldBlank.get(stat) >= wood.get(stat) && diamond.get(stat) >= goldBlank.get(stat)
                    && neptunium.get(stat) >= diamond.get(stat), "blanks climb in " + stat);
            check(helper, stat == Stat.COMFORT || ironBlank.get(stat) >= wood.get(stat) && diamond.get(stat) >= ironBlank.get(stat),
                    "iron climbs in " + stat);
        }
        check(helper, ironBlank.strength() > wood.strength() && diamond.strength() > ironBlank.strength()
                && neptunium.strength() > diamond.strength(), "each blank holds more");
        helper.succeed();
    }

    /** Big fish leave tackle too weak for them: never what the rod holds, mostly one class above, nearly always beyond. */
    static void bigFishNeedStrongRods(GameTestHelper helper) {
        TackleStats wooden = TackleStats.of(rod(RodMaterial.WOODEN, FishingItems.WOODEN_REEL.get()));
        check(helper, wooden.holdsUpTo() == 3 && wooden.tooStrong(3) == 0.0F && wooden.tooStrong(4) == 0.6F && wooden.tooStrong(5) == 0.9F,
                "a wooden rod holds fish up to medium");
        TackleStats diamond = TackleStats.of(rod(RodMaterial.DIAMOND, FishingItems.WOODEN_REEL.get()));
        check(helper, diamond.tooStrong(5) == 0.0F, "a diamond rod holds any fish");
        helper.succeed();
    }

    /**
     * A fish too strong for the rod seldom shows itself turning away (most of a weak rod's bites had swum up to the hook and
     * left): on a wooden rod a 30 lb cod turns away about one time in eight, mostly comes as one the rod holds, and the rest
     * take as rolled; a kind too heavy even at its smallest does not come about half the time (the rest: it takes as rolled, or
     * comes and turns away).
     */
    static void weakRodMeetsFishItHolds(GameTestHelper helper) {
        TackleStats wooden = TackleStats.of(rod(RodMaterial.WOODEN, FishingItems.WOODEN_REEL.get()));
        RandomSource random = RandomSource.create(11L);
        int trials = 2000;
        int refused = 0;
        int held = 0;
        for (int i = 0; i < trials; i++) {
            CatchRoll.Fit fit = CatchRoll.fit(Items.COD, 30.0D, wooden, random);
            if (fit.refuses()) {
                refused++;
                check(helper, fit.weight() == 30.0D, "a fish shown turning away keeps its weight");
            } else if (fit.weight() != 30.0D) {
                held++;
                check(helper, CatchRoll.power(Items.COD, fit.weight()) <= wooden.holdsUpTo() && fit.weight() >= 12.0D,
                        "a fitted cod is a good one the rod holds: " + fit.weight());
            }
        }
        float shown = (float) refused / trials;
        check(helper, shown > 0.08F && shown < 0.17F, "about one in eight turns away: " + shown);
        check(helper, held > trials * 0.4F, "most come as one the rod holds: " + held);
        check(helper, !CatchRoll.fit(Items.COD, 10.0D, wooden, random).refuses(), "a cod the rod holds never turns away for it");
        for (Item kind : FishGuide.kinds()) {
            if (Catches.minWeight(kind) >= 25.0D) {
                int none = 0;
                for (int i = 0; i < 200; i++) {
                    none += CatchRoll.fit(kind, Catches.minWeight(kind) + 1.0D, wooden, random)
                            .weight() < 0.0D ? 1 : 0;
                }
                check(helper, none > 70 && none < 130, kind + ", too heavy for wood at its smallest, about half the time does not come: "
                        + none);
                break;
            }
        }
        helper.succeed();
    }

    /** Comfort eases the line sooner between pulls; trophy points lean the weight up. */
    static void comfortAndTrophies(GameTestHelper helper) {
        RandomSource random = RandomSource.create(7L);
        int soft = easeTicks(new FishFight(2, 2, 1.0F, 1.36F, 0.08F, false, random), random);
        int hard = easeTicks(new FishFight(2, 2, 1.0F, 0.76F, -0.08F, false, random), random);
        check(helper, soft > 0 && hard > soft, "a comfortable rod's line eases sooner: " + soft + " against " + hard);

        ItemStack rod = rod(RodMaterial.WOODEN, FishingItems.WOODEN_REEL.get());
        AquaFishingRodItem.getHandler(rod).setStackInSlot(RodSlots.BOBBER, new ItemStack(FishingItems.PUFFER_FLOAT.get()));
        TackleStats puffer = TackleStats.of(rod);
        check(helper, puffer.get(Stat.TROPHY) == 1 && puffer.trophy(0.5D) > 0.6D && puffer.trophy(0.0D) == 0.0D && puffer.trophy(1.0D) == 1.0D,
                "a puffer float leans the weight toward the heavy end");
        helper.succeed();
    }

    /** Ticks from the drag's slip until the reel bites again, use let go; -1 if it never slips. */
    private static int easeTicks(FishFight fight, RandomSource random) {
        for (int i = 0; i < 400 && !fight.locked(); i++) {
            fight.tick(true, random);
        }
        if (!fight.locked()) {
            return -1;
        }
        int ticks = 0;
        while (fight.locked() && ticks < 400) {
            fight.tick(false, random);
            ticks++;
        }
        return ticks;
    }

    private static TackleStats blank(RodMaterial material) {
        return TackleStats.of(rod(material, FishingItems.WOODEN_REEL.get()));
    }

    private static ItemStack rod(RodMaterial material, Item reel) {
        ItemStack rod = new ItemStack(FishingItems.ROD.get());
        RodData.setMaterial(rod, material);
        if (reel != null) {
            RodData.setReel(rod, new ItemStack(reel));
        }
        return rod;
    }

    @SuppressWarnings("removal")
    private static Item item(String namespace, String path) {
        return BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(namespace, path));
    }

    private static void check(GameTestHelper helper, boolean condition, String what) {
        if (!condition) {
            helper.fail(what);
        }
    }
}
