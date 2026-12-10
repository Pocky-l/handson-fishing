package com.pockyl.handson_fishing.gametest;

import alabaster.crabbersdelight.common.block.entity.inventory.TackleBoxItemHandler;
import alabaster.crabbersdelight.common.item.component.TackleBoxContents;
import alabaster.crabbersdelight.common.registry.CDModDataComponents;
import alabaster.crabbersdelight.common.registry.CDModEntities;
import alabaster.crabbersdelight.common.registry.CDModItems;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.compat.CrabbersDelight;
import com.pockyl.handson_fishing.look.RodMaterial;
import com.pockyl.handson_fishing.tackle.CatchRoll;
import com.pockyl.handson_fishing.tackle.TackleEntity;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * The game tests that need Crabber's Delight: its tackle box works with our rod (a double lure, a barbed lure, its line, a bait and
 * its table, the wear of each), and its fishing spots give our float their luck and short wait. Registered only when it is
 * installed ({@link #register}); {@code runGameTestServerCrabbers} runs these.
 */
@PrefixGameTestTemplate(false)
public final class CrabbersTests {
    /** What its cod bait brings up: its table's four. */
    private static final Set<String> COD_BAIT = Set.of("minecraft:salmon", "minecraft:stick", "crabbersdelight:can",
            "crabbersdelight:message_bottle");

    private CrabbersTests() {
    }

    public static void register(RegisterGameTestsEvent event) {
        if (CrabbersDelight.loaded()) {
            event.register(CrabbersTests.class);
        }
    }

    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "pool")
    public static void tackleBoxWorksOnOurRod(GameTestHelper helper) {
        Anglers.Out out = Anglers.out(helper, RodMaterial.WOODEN, true, false);
        Player angler = out.player();
        TackleEntity tackle = out.tackle();
        helper.assertTrue(!CrabbersDelight.doubles(angler) && CrabbersDelight.castScale(angler) == 1.0D,
                "no tackle box: no second catch, a plain cast");
        ItemStack box = box(CDModItems.DOUBLE_LURE.get(), CDModItems.FISHING_LINE.get(), new ItemStack(Items.COD, 2));
        angler.getInventory().setItem(1, box);
        helper.assertTrue(CrabbersDelight.doubles(angler), "a double lure in the hotbar's tackle box brings a second catch");
        helper.assertTrue(CrabbersDelight.castScale(angler) == 1.5D, "its line casts half again as far");
        for (int i = 0; i < 20; i++) {
            List<ItemStack> caught = CatchRoll.roll(tackle);
            helper.assertTrue(!caught.isEmpty() && caught.stream().allMatch(stack -> COD_BAIT.contains(id(stack))),
                    "a cod for bait brings up what its table has, not " + caught);
        }
        CrabbersDelight.landed(angler);
        List<ItemStack> after = contents(angler.getInventory().getItem(1));
        helper.assertTrue(after.get(TackleBoxItemHandler.BAIT_SLOT_1).getCount() == 1, "a catch used one bait");
        helper.assertTrue(after.get(TackleBoxItemHandler.LURE_SLOT).getDamageValue() == 1, "the lure wore by one");
        helper.assertTrue(after.get(TackleBoxItemHandler.LINE_SLOT).getDamageValue() == 1, "the line wore by one");
        // Its automatic lure does nothing on our rod: it keeps whole.
        angler.getInventory().setItem(1, box(CDModItems.AUTOMATIC_LURE.get(), Items.AIR, ItemStack.EMPTY));
        CrabbersDelight.landed(angler);
        helper.assertTrue(contents(angler.getInventory().getItem(1)).get(TackleBoxItemHandler.LURE_SLOT).getDamageValue() == 0,
                "the automatic lure, idle on our rod, did not wear");
        helper.succeed();
    }

    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "pool")
    public static void barbedLureHoldsTheTake(GameTestHelper helper) {
        Anglers.Out out = Anglers.out(helper, RodMaterial.WOODEN, true, false);
        out.player().getInventory().setItem(1, box(CDModItems.BARBED_LURE.get(), Items.AIR, ItemStack.EMPTY));
        for (int i = 0; i < 20; i++) {
            int window = out.tackle().onLine().strikeWindow();
            helper.assertTrue(window >= 60, "a barbed lure keeps the take open 60 ticks at least, not " + window);
        }
        helper.succeed();
    }

    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "pool")
    public static void fishingSpotLuresAndHurries(GameTestHelper helper) {
        Anglers.Out out = Anglers.out(helper, RodMaterial.WOODEN, true, false);
        TackleEntity tackle = out.tackle();
        helper.assertTrue(CrabbersDelight.spotLuck(tackle) < 0.0F && CrabbersDelight.waitCap(tackle) == Integer.MAX_VALUE,
                "outside a fishing spot: its luck penalty, the wait as ever");
        // Held as an entity: this class is read without Crabber's Delight too (it registers these tests), and no type of its
        // own may need loading then.
        Entity spot = CDModEntities.FISHING_SPOT.get().create(helper.getLevel());
        helper.assertTrue(spot != null, "a fishing spot is made");
        spot.setPos(tackle.getX(), tackle.getY(), tackle.getZ());
        helper.getLevel().addFreshEntity(spot);
        helper.assertTrue(CrabbersDelight.spotLuck(tackle) == 6.0F, "a fishing spot gives its luck to our float");
        helper.assertTrue(CrabbersDelight.waitCap(tackle) == 60, "a fishing spot cuts the wait for a bite");
        for (int i = 0; i < 20; i++) {
            helper.assertTrue(tackle.onLine().fullWait() <= 60, "no wait in a fishing spot is longer than 60 ticks");
        }
        spot.discard();
        helper.succeed();
    }

    /** A tackle box with {@code lure} and {@code line} in their slots and {@code bait} in the first bait slot. */
    private static ItemStack box(Item lure, Item line, ItemStack bait) {
        List<ItemStack> items = new ArrayList<>();
        for (int i = 0; i < TackleBoxItemHandler.SLOTS; i++) {
            items.add(ItemStack.EMPTY);
        }
        items.set(TackleBoxItemHandler.LURE_SLOT, new ItemStack(lure));
        items.set(TackleBoxItemHandler.LINE_SLOT, new ItemStack(line));
        items.set(TackleBoxItemHandler.BAIT_SLOT_1, bait);
        ItemStack box = new ItemStack(CDModItems.TACKLE_BOX.get());
        box.set(CDModDataComponents.TACKLE_BOX_CONTENTS.get(), new TackleBoxContents(items));
        return box;
    }

    private static List<ItemStack> contents(ItemStack box) {
        TackleBoxContents contents = box.get(CDModDataComponents.TACKLE_BOX_CONTENTS.get());
        return contents == null ? List.of() : contents.items();
    }

    private static String id(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }
}
