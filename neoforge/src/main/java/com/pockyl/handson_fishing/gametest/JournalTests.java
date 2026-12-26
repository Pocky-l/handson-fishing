package com.pockyl.handson_fishing.gametest;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import com.pockyl.handson_fishing.angler.AnglerProgress;
import com.pockyl.handson_fishing.angler.FishGuide;
import com.pockyl.handson_fishing.angler.FishTraits;
import com.pockyl.handson_fishing.compat.Aquaculture;
import com.pockyl.handson_fishing.tackle.CatchWeights;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static com.pockyl.handson_fishing.gametest.FightTests.check;

/**
 * The journal's book of fish: every fish our rod catches in this pack, whichever mod adds it (vanilla's four alone, Aquaculture's),
 * each with its water. Runs in every game-test run; the parts about Aquaculture only where it is installed.
 */
@PrefixGameTestTemplate(false)
public final class JournalTests {
    private JournalTests() {
    }

    /**
     * A caught fish is called by its creature's name, a cod and not raw cod, in the book and in what the angler is told; one
     * of no creature by its item's name.
     */
    @GameTest(template = "pool", timeoutTicks = 40, batch = "fish_name")
    public static void caughtFishCalledByItsOwnName(GameTestHelper helper) {
        check(helper, key(FishGuide.name(Items.COD)).equals("entity.minecraft.cod")
                && key(FishGuide.name(Items.SALMON)).equals("entity.minecraft.salmon"), "a cod is a cod: " + FishGuide.name(Items.COD));
        check(helper, key(FishGuide.name(Items.KELP)).equals(Items.KELP.getDescriptionId()), "with no creature the item's name");
        for (Item kind : FishGuide.kinds()) {
            String name = FishGuide.name(kind).getString();
            check(helper, !name.isBlank() && !name.startsWith("entity.") && !name.startsWith("item."), kind + " has a name to read: " + name);
        }
        ItemStack named = new ItemStack(Items.COD);
        named.set(DataComponents.CUSTOM_NAME, Component.literal("Bob"));
        check(helper, FishGuide.name(named).getString().equals("Bob"), "a name given by a player is kept");

        List<Component> told = new ArrayList<>();
        ServerPlayer player = listening(helper, told);
        // Just past a level's mark: the first cod must not bring the next, told in the new kind's place.
        AnglerProgress.of(player).setXp(55);
        AnglerProgress.of(player).passGates(3);
        CatchWeights.landed(player, new ItemStack(Items.COD), new CatchWeights.Weighed(8.0D, 0.1D, false, 1, false));
        CatchWeights.landed(player, new ItemStack(Items.COD), new CatchWeights.Weighed(9.0D, 0.12D, false, 1, false));
        CatchWeights.landed(player, new ItemStack(Items.COD), new CatchWeights.Weighed(200.0D, 1.2D, true, 1, false));
        CatchWeights.landed(player, new ItemStack(Items.COD), new CatchWeights.Weighed(8.0D, 0.1D, false, 1, true));
        helper.getLevel().getServer().getPlayerList().remove(player);
        for (String message : List.of("new_kind", "record", "giant", "again")) {
            check(helper, told.stream().anyMatch(line -> line.getContents() instanceof TranslatableContents words
                    && words.getKey().equals("message.handson_fishing." + message) && words.getArgs()[0] instanceof Component name
                    && key(name).equals("entity.minecraft.cod")), "the line " + message + " names a cod: " + told);
        }
        helper.succeed();
    }

    /** A joined player who writes down what they are told. */
    private static ServerPlayer listening(GameTestHelper helper, List<Component> told) {
        ServerLevel level = helper.getLevel();
        GameProfile profile = new GameProfile(UUID.randomUUID(), "test-listener");
        ServerPlayer player = new ServerPlayer(level.getServer(), level, profile, ClientInformation.createDefault()) {
            @Override
            public void displayClientMessage(Component message, boolean actionBar) {
                told.add(message);
            }
        };
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        Anglers.takesOtherMods(connection);
        level.getServer().getPlayerList().placeNewPlayer(connection, player, CommonListenerCookie.createInitial(profile, false));
        return player;
    }

    private static String key(Component name) {
        return name.getContents() instanceof TranslatableContents words ? words.getKey() : name.getString();
    }

    /** The book lists the pack's fish: vanilla's four alone, more with each fishing mod, lava fish too; never a fish of the void. */
    @GameTest(template = "empty")
    public static void bookListsEveryFishOfThePack(GameTestHelper helper) {
        List<Item> kinds = FishGuide.kinds();
        check(helper, kinds.containsAll(FishGuide.gateKinds()), "vanilla's and Aquaculture's kinds are in the book: " + kinds);
        for (Item kind : kinds) {
            check(helper, FishGuide.gateKind(kind) || FishTraits.of(kind) != null, "another mod's listed kind is a fish we weigh: " + kind);
        }
        if (kinds.stream().allMatch(kind -> namespace(kind).equals("minecraft"))) {
            check(helper, kinds.equals(List.of(Items.COD, Items.SALMON, Items.PUFFERFISH, Items.TROPICAL_FISH)),
                    "alone the book is vanilla's four fish: " + kinds);
        }
        helper.succeed();
    }

    private static String namespace(Item kind) {
        return BuiltInRegistries.ITEM.getKey(kind).getNamespace();
    }
}
