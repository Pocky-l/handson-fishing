package com.pockyl.handson_fishing.gametest;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.compat.CrabbersDelight;
import com.pockyl.handson_fishing.compat.Tide;
import com.pockyl.handson_fishing.look.RodMaterial;
import com.pockyl.handson_fishing.tackle.Catch;
import com.pockyl.handson_fishing.tackle.CatchRoll;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.function.Predicate;

import static com.pockyl.handson_fishing.gametest.FightTests.check;

/** What the water gives, as Aquaculture 2 gives it: the angler's level picks the fish, never turns a fish into junk. */
@GameTestHolder(HandsOnFishing.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CatchChanceTests {
    private static final String CRITTERS = "crittersandcompanions";

    private CatchChanceTests() {
    }

    /** A fish that does not fit the level is rolled again among fish alone: junk rolled meanwhile is passed over. */
    @GameTest(template = "pool", timeoutTicks = 20)
    public static void levelNeverTurnsFishIntoJunk(GameTestHelper helper) {
        Predicate<Item> comes = item -> item != Items.PUFFERFISH;
        Predicate<Item> fits = item -> item == Items.SALMON;
        // Too big (does not come): junk twice, then a small cod, then a salmon that fits.
        List<ItemStack> picked = Catch.forLevel(List.of(new ItemStack(Items.PUFFERFISH)),
                rolls(Items.LEATHER_BOOTS, Items.STICK, Items.COD, Items.SALMON), comes, fits);
        check(helper, picked != null && picked.get(0).is(Items.SALMON), "not the fitting salmon: " + picked);
        // Too big, and only junk after it: nothing comes, no junk in its place.
        check(helper, Catch.forLevel(List.of(new ItemStack(Items.PUFFERFISH)), rolls(Items.LEATHER_BOOTS, Items.STICK), comes,
                fits) == null, "junk took a big fish's place");
        // Too small, only junk after it: the small fish still comes.
        List<ItemStack> small = Catch.forLevel(List.of(new ItemStack(Items.COD)), rolls(Items.LEATHER_BOOTS), comes, fits);
        check(helper, small != null && small.get(0).is(Items.COD), "a small fish turned into junk: " + small);
        helper.succeed();
    }

    /** Rolled at a cast float, the water gives fish about nine times in ten and junk about once, as Aquaculture's table does. */
    @GameTest(template = "pool", timeoutTicks = 40)
    public static void waterGivesFishAndJunkAsAquaculture(GameTestHelper helper) {
        Anglers.Out angler = Anglers.out(helper, RodMaterial.WOODEN, true, false);
        int fish = 0;
        int swapped = 0;
        int rolls = 3000;
        for (int i = 0; i < rolls; i++) {
            List<ItemStack> loot = CatchRoll.roll(angler.tackle());
            if (!loot.isEmpty() && CRITTERS.equals(BuiltInRegistries.ITEM.getKey(loot.get(0).getItem()).getNamespace())) {
                swapped++;
            } else if (!loot.isEmpty() && loot.get(0).is(ItemTags.FISHES)) {
                fish++;
            }
        }
        double share = fish / (double) (rolls - swapped);
        angler.leave(helper);
        // 170 fish to 20 junk in a pool too small for treasure: 89.5% (Aquaculture's goldfish in its junk adds a little).
        // With Tide the pool, deep underground, gives Tide's own junk, treasure and crates in vanilla's junk's place: about 79%.
        // With Crabber's Delight a float outside its fishing spots has its luck penalty, more junk by its own design: about 83%.
        double least = Tide.loaded() ? 0.7D : CrabbersDelight.loaded() ? 0.78D : 0.85D;
        check(helper, share > least && share < 0.94D, "fish share " + share);
        // Critters and Companions' own loot modifier swaps 15% of all that vanilla's table gives, on any rod, for its clam (two in
        // three) or its koi. That takes the share of fish down to 81%; what it leaves alone keeps the water's share.
        double swaps = swapped / (double) rolls;
        check(helper, ModList.get().isLoaded(CRITTERS) ? swaps > 0.12D && swaps < 0.18D : swapped == 0, "swapped by Critters: " + swaps);
        helper.succeed();
    }

    private static java.util.function.Supplier<List<ItemStack>> rolls(Item... items) {
        Deque<Item> left = new ArrayDeque<>(List.of(items));
        return () -> left.isEmpty() ? List.of() : List.of(new ItemStack(left.poll()));
    }
}
