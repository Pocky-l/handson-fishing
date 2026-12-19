package com.pockyl.handson_fishing.gametest;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import com.pockyl.handson_fishing.angler.AnglerProgress;
import com.pockyl.handson_fishing.angler.Catches;
import com.pockyl.handson_fishing.angler.FishGuide;
import com.pockyl.handson_fishing.look.RodMaterial;
import com.pockyl.handson_fishing.registry.FishingItems;
import com.pockyl.handson_fishing.tackle.TackleState;

import java.util.List;

/** The angler's side: rods that never wear, stars and sizes of a catch, experience and levels, big fish kept from beginners. */
final class AnglerTests {
    private AnglerTests() {
    }

    /** A rod takes no wear, and an old worn one shows as new. */
    static void rodsNeverWear(GameTestHelper helper) {
        ItemStack rod = new ItemStack(FishingItems.ROD.get());
        check(helper, !rod.isDamageableItem(), "a rod is not damageable");
        rod.setDamageValue(30);
        check(helper, rod.getDamageValue() == 0 && !rod.isBarVisible(), "a rod's wear stays at none");
        helper.succeed();
    }

    /** Stars by share of the kind's largest, five for a giant; a heavier fish is drawn bigger, a giant biggest. */
    static void catchStarsAndSize(GameTestHelper helper) {
        check(helper, Catches.stars(0.2D, false) == 1 && Catches.stars(0.5D, false) == 2 && Catches.stars(0.7D, false) == 3
                && Catches.stars(0.95D, false) == 4 && Catches.stars(1.6D, true) == 5, "stars by share");
        Item cod = Items.COD;
        double max = Catches.maxWeight(cod);
        float small = Catches.scale(cod, Catches.minWeight(cod));
        float big = Catches.scale(cod, max);
        float giant = Catches.scale(cod, max * 2.0D);
        check(helper, small < 1.0F && big > 1.0F && giant > big, "sizes by weight: " + small + " " + big + " " + giant);
        ItemStack fish = new ItemStack(cod);
        Catches.write(fish, max * 1.5D, 1.5D, true);
        check(helper, Catches.stars(fish) == 5 && Catches.giant(fish) && Catches.weight(fish) > max && Catches.scale(fish) > big,
                "a giant's stack carries its weight and stars");
        helper.succeed();
    }

    /** Experience makes levels; each level opens bigger fish, and giants come only to the experienced. */
    static void levels(GameTestHelper helper) {
        check(helper, AnglerProgress.level(0) == 1 && AnglerProgress.level(AnglerProgress.xpFor(AnglerProgress.MAX_LEVEL)) == AnglerProgress.MAX_LEVEL,
                "levels from experience");
        check(helper, AnglerProgress.sizeShare(1) < 0.5D && AnglerProgress.sizeShare(AnglerProgress.MAX_LEVEL) == 1.0D
                && AnglerProgress.comes(12.0D, 1) && !AnglerProgress.comes(30.0D, 1) && AnglerProgress.comes(500.0D, AnglerProgress.MAX_LEVEL),
                "a beginner meets small fish and no big kinds");
        check(helper, AnglerProgress.giantChance(1, 3) == 0.0D && AnglerProgress.giantChance(AnglerProgress.MAX_LEVEL, 0) > 0.0D,
                "giants come to the experienced");
        check(helper, AnglerProgress.sizeFloor(1) == 0.0D && AnglerProgress.sizeFloor(AnglerProgress.MAX_LEVEL) >= 0.5D
                && !AnglerProgress.tooSmall(2.0D, 1) && AnglerProgress.tooSmall(2.0D, AnglerProgress.MAX_LEVEL)
                && !AnglerProgress.tooSmall(50.0D, AnglerProgress.MAX_LEVEL), "a master meets no small fish");
        double atStart = AnglerProgress.giantLength(AnglerProgress.xpFor(AnglerProgress.GIANT_LEVEL));
        double atTop = AnglerProgress.giantLength(AnglerProgress.xpFor(AnglerProgress.MAX_LEVEL));
        double longest = AnglerProgress.giantLength(AnglerProgress.GIANT_XP_FULL * 2);
        check(helper, AnglerProgress.giantLength(AnglerProgress.xpFor(AnglerProgress.GIANT_LEVEL) - 1) == 0.0D
                && atStart == AnglerProgress.GIANT_FIRST_LENGTH && atStart < atTop && atTop < longest
                && longest == AnglerProgress.GIANT_LONGEST, "giants grow with experience, past the top level: " + atStart + ", "
                + atTop + ", " + longest);
        check(helper, Catches.scale(Items.COD, Catches.maxWeight(Items.COD) * 500.0D) > 5.0F,
                "a monster is drawn many times its kind's size");

        Player player = helper.makeMockPlayer(net.minecraft.world.level.GameType.CREATIVE);
        AnglerProgress progress = AnglerProgress.of(player);
        AnglerProgress.Landed first = progress.add(Items.COD, 3.0D, 2, 2, false);
        AnglerProgress.Landed second = progress.add(Items.COD, 4.5D, 3, 2, false);
        AnglerProgress.Record record = AnglerProgress.of(player).record(Items.COD);
        check(helper, first.newKind() && !second.newKind() && second.newBest() && record != null && record.count() == 2
                && record.best() == 4.5D && record.stars() == 3, "the record of a kind: " + record);
        progress.setXp(AnglerProgress.xpFor(5) - 1);
        progress.passGates(5);
        AnglerProgress.Landed up = progress.add(Items.SALMON, 2.0D, 1, 2, false);
        check(helper, up.levelBefore() == 4 && up.levelAfter() == 5, "a catch raises the level: " + up);
        helper.succeed();
    }

    /** A tuna (Aquaculture's; registered only with it) never comes to a beginner's bait; to an old hand it does. */
    static void bigFishKeepAway(GameTestHelper helper) {
        Anglers.Out beginner = Anglers.out(helper, RodMaterial.NEPTUNIUM, true, false);
        Anglers.Out master = Anglers.out(helper, RodMaterial.NEPTUNIUM, true, false);
        AnglerProgress.of(master.player()).setXp(AnglerProgress.xpFor(AnglerProgress.MAX_LEVEL));
        AnglerProgress.of(master.player()).passGates(AnglerProgress.MAX_LEVEL);
        Item tuna = item("aquaculture", "tuna");
        helper.runAfterDelay(5, () -> {
            beginner.tackle().onLine().somethingComes(List.of(new ItemStack(tuna)));
            master.tackle().onLine().somethingComes(List.of(new ItemStack(tuna)));
            check(helper, beginner.tackle().state() == TackleState.WAIT && beginner.tackle().fishWeight() == 0.0F,
                    "nothing comes to the beginner: " + beginner.tackle().state());
            check(helper, master.tackle().fishWeight() > 0.0F, "the tuna comes to the master");
            check(helper, FishGuide.levelFor(tuna) > 1, "the journal says when a tuna starts to come: " + FishGuide.levelFor(tuna));
            beginner.leave(helper);
            master.leave(helper);
            helper.succeed();
        });
    }

    /** {@code /angler} sets a player's level, adds experience, tells it, and resets it. */
    static void command(GameTestHelper helper) {
        Anglers.Out angler = Anglers.out(helper, RodMaterial.WOODEN, true, true);
        net.minecraft.server.MinecraftServer server = helper.getLevel().getServer();
        net.minecraft.commands.CommandSourceStack source = server.createCommandSourceStack().withPosition(angler.player().position()).withLevel(helper.getLevel()).withSuppressedOutput();
        // The nearest player: other tests join players of the same name.
        String who = "@p";
        String failed = run(server, source, "angler level set " + who + " 5");
        check(helper, AnglerProgress.of(angler.player()).level() == 5, "level set to 5: " + failed);
        run(server, source, "angler xp add " + who + " 3000");
        check(helper, AnglerProgress.of(angler.player()).level() == 5, "experience alone stops at the journal's gate");
        run(server, source, "angler level set " + who + " " + AnglerProgress.MAX_LEVEL);
        check(helper, AnglerProgress.of(angler.player()).level() == AnglerProgress.MAX_LEVEL, "level set to the top");
        run(server, source, "angler reset " + who);
        check(helper, AnglerProgress.of(angler.player()).xp() == 0, "reset");
        angler.leave(helper);
        helper.succeed();
    }

    /** Runs a command; what went wrong, or null. */
    private static String run(net.minecraft.server.MinecraftServer server, net.minecraft.commands.CommandSourceStack source, String command) {
        // 26.4.1 line: a command is parsed by the server's parse box and run from its result (no dispatcher to execute on).
        net.minecraft.commands.ParseBox.Result parsed = server.getCommands().parseBox()
                .parse(command, net.minecraft.commands.ParseContext.of(source));
        try {
            parsed.unpack();
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
            return e.getMessage();
        }
        net.minecraft.commands.Commands.performCommand(source, parsed, command);
        return null;
    }

    @SuppressWarnings("removal")
    private static Item item(String namespace, String path) {
        return BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath(namespace, path));
    }

    private static void check(GameTestHelper helper, boolean condition, String what) {
        if (!condition) {
            helper.fail(what);
        }
    }
}
