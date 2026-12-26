package com.pockyl.handson_fishing.gametest;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.angler.AnglerProgress;
import com.pockyl.handson_fishing.angler.Catches;
import com.pockyl.handson_fishing.angler.FishGuide;
import com.pockyl.handson_fishing.angler.FishTraits;
import com.pockyl.handson_fishing.compat.Aquaculture;
import com.pockyl.handson_fishing.compat.CatchPool;
import com.pockyl.handson_fishing.compat.Starcatcher;
import com.pockyl.handson_fishing.compat.Tide;
import com.pockyl.handson_fishing.compat.starcatcher.StarcatcherBridge;
import com.pockyl.handson_fishing.compat.tide.TideBridge;
import com.pockyl.handson_fishing.look.RodMaterial;
import com.pockyl.handson_fishing.tackle.CatchRoll;
import com.pockyl.handson_fishing.tackle.TackleState;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static com.pockyl.handson_fishing.gametest.FightTests.check;

/**
 * Aquaculture, Tide and Starcatcher in one game: each one's fish still come, each kind from one of them only, and a catch is written
 * down once by each. Registered only with all three ({@link #register}); {@code runGameTestServerTogether} runs these, beside the
 * tests of each.
 */
@PrefixGameTestTemplate(false)
public final class TogetherTests {
    private TogetherTests() {
    }

    public static void register(RegisterGameTestsEvent event) {
        if (Aquaculture.loaded() && Tide.loaded() && Starcatcher.loaded()) {
            event.register(TogetherTests.class);
        }
    }

    /** Two thousand bites: fish of all three come, each weighed and with a page in the journal. */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "pool", batch = "together", timeoutTicks = 40)
    public static void fishOfAllThreeCome(GameTestHelper helper) {
        Anglers.Out angler = Anglers.out(helper, RodMaterial.WOODEN, true, false);
        Map<String, Integer> mods = new TreeMap<>();
        for (int i = 0; i < 2000; i++) {
            List<ItemStack> loot = CatchRoll.roll(angler.tackle());
            if (loot.isEmpty() || !FishTraits.isFish(loot.get(0))) {
                continue;
            }
            Item kind = loot.get(0).getItem();
            mods.merge(BuiltInRegistries.ITEM.getKey(kind).getNamespace(), 1, Integer::sum);
            check(helper, FishTraits.of(kind) != null, kind + " has weights");
            check(helper, FishGuide.listed(kind), kind + " has a page");
        }
        CatchPool starcatchers = Starcatcher.pool(angler.tackle(), angler.player(), angler.rod(), ItemStack.EMPTY, kind -> true);
        for (int i = 0; i < 500; i++) {
            String mod = BuiltInRegistries.ITEM.getKey(starcatchers.pick(angler.player().getRandom()).getItem()).getNamespace();
            check(helper, !mod.equals(Aquaculture.MOD_ID) && !mod.equals(Tide.MOD_ID), "Starcatcher gives no fish that come already: " + mod);
        }
        angler.leave(helper);
        HandsOnFishing.LOGGER.info("Fish by mod with Aquaculture, Tide and Starcatcher together: {}", mods);
        int all = mods.values().stream().mapToInt(Integer::intValue).sum();
        for (String mod : List.of(Aquaculture.MOD_ID, Tide.MOD_ID, Starcatcher.MOD_ID)) {
            check(helper, mods.getOrDefault(mod, 0) * 20 > all, "one fish in twenty at least is " + mod + "'s: " + mods);
        }
        helper.succeed();
    }

    /** One cod landed: once in our journal, in Tide's and in Starcatcher's guide, one cod in the bag. */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "pool", batch = "together", timeoutTicks = 100)
    public static void oneCatchIsWrittenDownOnce(GameTestHelper helper) {
        Anglers.Out angler = Anglers.out(helper, RodMaterial.NEPTUNIUM, true, true);
        ServerPlayer player = (ServerPlayer) angler.player();
        angler.tackle().onLine().hook(List.of(new ItemStack(Items.COD)), angler.rod());
        angler.tackle().to(TackleState.LIFT);
        helper.runAfterDelay(24, angler::use);
        helper.runAfterDelay(80, () -> {
            check(helper, angler.tackle().isRemoved(), "it was landed");
            check(helper, player.getInventory().countItem(Items.COD) == 1, "one cod: " + player.getInventory().countItem(Items.COD));
            ItemStack cod = player.getInventory().items.stream().filter(stack -> stack.is(Items.COD)).findFirst().orElseThrow();
            check(helper, Catches.weight(cod) > 0.0D, "weighed");
            check(helper, AnglerProgress.of(player).catches() == 1, "once in our journal");
            check(helper, TideBridge.inJournal(player, Items.COD), "in Tide's journal");
            check(helper, StarcatcherBridge.timesCaught(player, Items.COD) == 1,
                    "once in Starcatcher's guide: " + StarcatcherBridge.timesCaught(player, Items.COD));
            StarcatcherTests.nothingFailed(helper);
            angler.leave(helper);
            helper.succeed();
        });
    }
}
