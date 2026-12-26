package com.pockyl.handson_fishing.gametest;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.compat.Starcatcher;
import com.pockyl.handson_fishing.look.RodMaterial;
import com.pockyl.handson_fishing.registry.FishingItems;
import com.pockyl.handson_fishing.rod.RodData;
import com.pockyl.handson_fishing.rod.RodTackle;
import com.pockyl.handson_fishing.rod.Tackle;
import com.pockyl.handson_fishing.station.RodSlots;
import com.pockyl.handson_fishing.tackle.AnglerLink;
import com.pockyl.handson_fishing.tackle.FishFight;
import com.pockyl.handson_fishing.tackle.TackleEntity;
import com.pockyl.handson_fishing.tackle.TackleState;

import java.util.List;

import static com.pockyl.handson_fishing.gametest.FightTests.check;

/** A fish that gets away takes the bait: what becomes of the cast, whose bait it was, and what the held button does then. */
@GameTestHolder(HandsOnFishing.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BaitTests {
    /** Ticks between a held use's repeats, as vanilla has them. */
    private static final int REPEAT = 4;

    private BaitTests() {
    }

    /**
     * The hook torn out with the last bait on it: the line comes in, and use held on casts nothing and touches nothing in the off
     * hand; let go and pressed anew, it casts with the next bait.
     */
    @GameTest(template = "pool", timeoutTicks = 200)
    public static void heldButtonDoesNotCastAgain(GameTestHelper helper) {
        Anglers.pour(helper);
        // A joined one: Project MMO takes every player that uses an item for one.
        ServerPlayer player = (ServerPlayer) Anglers.onBank(helper, true);
        player.setGameMode(GameType.SURVIVAL);
        player.getFoodData().setFoodLevel(10);
        player.setItemInHand(InteractionHand.MAIN_HAND, baited(RodMaterial.WOODEN, new ItemStack(Items.BREAD)));
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.BREAD, 3));
        TackleEntity tackle = out(helper, player, InteractionHand.MAIN_HAND);
        int[] tick = {0};
        helper.onEachTick(() -> {
            tick[0]++;
            if (tick[0] == 5) {
                tackle.onLine().hook(List.of(new ItemStack(Items.COD)), player.getMainHandItem());
            } else if (tick[0] == 20) {
                tackle.onLine().fight().escapeNow(FishFight.Escape.TORN);
            }
            if (tick[0] > 5 && tick[0] < 60 && tick[0] % REPEAT == 0) {
                press(player);
            }
            if (tick[0] > 24 && tick[0] < 70) {
                check(helper, tackle.isRemoved(), "with no bait left the line comes in");
                check(helper, AnglerLink.of(player) == null, "the held button cast again, tick " + tick[0]);
                check(helper, player.getOffhandItem().getCount() == 3 && !player.isUsingItem(), "the off hand's bread stays: " + player.getOffhandItem());
            } else if (tick[0] == 70) {
                press(player);
                TackleEntity next = AnglerLink.of(player);
                check(helper, next != null && next.baited() && player.getOffhandItem().getCount() == 2, "a new press casts with the next bait");
                next.discard();
                helper.getLevel().getServer().getPlayerList().remove(player);
                helper.succeed();
            }
        });
    }

    /**
     * Every bait of every mod installed: one that is spent brings the line in, one that wears stays on the hook and the float waits on;
     * Aquaculture's on their last use are spent like the rest.
     */
    @GameTest(template = "pool", timeoutTicks = 40)
    public static void everyBaitLost(GameTestHelper helper) {
        Anglers.pour(helper);
        int spent = 0;
        int kept = 0;
        for (Item item : BuiltInRegistries.ITEM) {
            ItemStack bait = new ItemStack(item);
            if (!Tackle.fits(RodTackle.BAIT, bait)) {
                continue;
            }
            boolean stays = Starcatcher.liveBait(bait) || bait.isDamageableItem() && bait.getMaxDamage() > 1;
            lose(helper, bait, stays);
            if (stays && bait.isDamageableItem()) {
                ItemStack last = new ItemStack(item);
                last.setDamageValue(last.getMaxDamage() - 1);
                lose(helper, last, false);
            }
            spent += stays ? 0 : 1;
            kept += stays ? 1 : 0;
        }
        check(helper, spent > 0, "vanilla's baits at least are spent");
        HandsOnFishing.LOGGER.info("Baits lost with a fish: {} spent, {} stay on", spent, kept);
        helper.succeed();
    }

    /** A fish gets away with {@code bait} on the hook: {@code stays}, the float waits on with it; else the line is in. */
    private static void lose(GameTestHelper helper, ItemStack bait, boolean stays) {
        String name = String.valueOf(BuiltInRegistries.ITEM.getKey(bait.getItem()));
        Player player = Anglers.onBank(helper, false);
        player.setItemInHand(InteractionHand.MAIN_HAND, baited(RodMaterial.WOODEN, bait));
        TackleEntity tackle = out(helper, player, InteractionHand.MAIN_HAND);
        escape(tackle, player.getMainHandItem());
        if (!stays) {
            check(helper, bait(player.getMainHandItem()).isEmpty() && tackle.isRemoved(), name + " is spent, the line in: " + tackle.state());
            press(player);
            check(helper, AnglerLink.of(player) == null, name + ": the held button cast again");
            return;
        }
        tackle.tick();
        check(helper, !bait(player.getMainHandItem()).isEmpty() && !tackle.isRemoved() && tackle.state() == TackleState.WAIT,
                name + " stays on, the float waits: " + tackle.state());
        tackle.discard();
    }

    /** A spoon stays on the line whatever gets away, and the bait waiting unused on the hook is not touched. */
    @GameTest(template = "pool", timeoutTicks = 40)
    public static void spoonKeepsTheCast(GameTestHelper helper) {
        Anglers.pour(helper);
        Player player = Anglers.onBank(helper, false);
        ItemStack rod = baited(RodMaterial.WOODEN, new ItemStack(Items.BREAD));
        RodData.setLure(rod, new ItemStack(Anglers.item(HandsOnFishing.MOD_ID, "copper_spoon")));
        player.setItemInHand(InteractionHand.MAIN_HAND, rod);
        TackleEntity tackle = out(helper, player, InteractionHand.MAIN_HAND);
        check(helper, tackle.spoon(), "a spoon is on");
        escape(tackle, rod);
        tackle.tick();
        check(helper, !tackle.isRemoved() && tackle.state() == TackleState.SPOON && !bait(rod).isEmpty(), "the spoon swims on: " + tackle.state());
        tackle.discard();
        helper.succeed();
    }

    /**
     * One of our rods in each hand, the line out from the off hand's: that rod pays its bait for a fish lost and for a fish landed,
     * also when both rods are the same.
     */
    @GameTest(template = "pool", timeoutTicks = 40)
    public static void theCastRodPays(GameTestHelper helper) {
        Anglers.pour(helper);
        for (RodMaterial other : new RodMaterial[] {RodMaterial.IRON, RodMaterial.WOODEN}) {
            for (boolean lands : new boolean[] {false, true}) {
                String what = other + (lands ? ", landed" : ", lost");
                Player player = Anglers.onBank(helper, false);
                ItemStack cast = baited(RodMaterial.WOODEN, new ItemStack(Items.BREAD));
                player.setItemInHand(InteractionHand.OFF_HAND, cast);
                TackleEntity tackle = out(helper, player, InteractionHand.OFF_HAND);
                ItemStack second = baited(other, new ItemStack(Items.BREAD));
                player.setItemInHand(InteractionHand.MAIN_HAND, second);
                tackle.onLine().trusting();
                // A cod and no roll of the water: junk is never lost.
                tackle.onLine().somethingComes(List.of(new ItemStack(Items.COD)), false);
                tackle.onLine().arrive();
                check(helper, tackle.use(player) && tackle.state() == TackleState.FIGHT, "struck: " + tackle.state());
                if (lands) {
                    tackle.to(TackleState.LIFT);
                    tackle.discard();
                } else {
                    tackle.onLine().fight().escapeNow(FishFight.Escape.THROWN);
                    tackle.tick();
                }
                check(helper, bait(cast).isEmpty() && !bait(second).isEmpty(), what + ": the wrong rod paid");
                if (!tackle.isRemoved()) {
                    tackle.discard();
                }
            }
        }
        Anglers.clearFish(helper);
        helper.succeed();
    }

    /** The catch hangs out of the water and another of our rods is taken in hand: the rod that caught it still pays. */
    @GameTest(template = "pool", timeoutTicks = 40)
    public static void theRodPutAwayPays(GameTestHelper helper) {
        Anglers.pour(helper);
        Player player = Anglers.onBank(helper, false);
        ItemStack cast = baited(RodMaterial.WOODEN, new ItemStack(Items.BREAD));
        player.setItemInHand(InteractionHand.MAIN_HAND, cast);
        TackleEntity tackle = out(helper, player, InteractionHand.MAIN_HAND);
        tackle.onLine().hook(List.of(new ItemStack(Items.COD)), cast);
        tackle.to(TackleState.LIFT);
        ItemStack second = baited(RodMaterial.IRON, new ItemStack(Items.BREAD));
        player.setItemInHand(InteractionHand.MAIN_HAND, second);
        tackle.discard();
        check(helper, bait(cast).isEmpty() && !bait(second).isEmpty(), "the wrong rod paid");
        helper.succeed();
    }

    private static void escape(TackleEntity tackle, ItemStack rod) {
        tackle.onLine().hook(List.of(new ItemStack(Items.COD)), rod);
        tackle.onLine().fight().escapeNow(FishFight.Escape.TORN);
        tackle.tick();
    }

    /** Our rod with a reel, an iron hook and {@code bait} on it. */
    private static ItemStack baited(RodMaterial material, ItemStack bait) {
        ItemStack rod = Anglers.rod(material, true, true);
        RodTackle.slots(rod).setStackInSlot(RodSlots.HOOK, new ItemStack(FishingItems.IRON_HOOK.get()));
        RodTackle.slots(rod).setStackInSlot(RodSlots.BAIT, bait);
        return rod;
    }

    private static ItemStack bait(ItemStack rod) {
        return RodTackle.bait(rod);
    }

    private static TackleEntity out(GameTestHelper helper, Player player, InteractionHand hand) {
        return TackleEntity.placed(player, player.getItemInHand(hand), helper.absoluteVec(new Vec3(5.5D, 1.85D, 5.5D)), TackleState.WAIT);
    }

    /** The use button on both hands in turn, as the game's own client goes through them: the first that takes the use ends it. */
    private static void press(Player player) {
        for (InteractionHand hand : InteractionHand.values()) {
            var taken = CommonHooks.onItemRightClick(player, hand);
            if (taken == null) {
                taken = player.getItemInHand(hand).use(player.level(), player, hand).getResult();
            }
            if (taken.consumesAction()) {
                return;
            }
        }
    }
}
