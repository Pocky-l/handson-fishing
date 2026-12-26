package com.pockyl.handson_fishing.gametest;

import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.angler.AnglerProgress;
import com.pockyl.handson_fishing.angler.Catches;
import com.pockyl.handson_fishing.angler.Hints;
import com.pockyl.handson_fishing.tackle.CatchWeights;

import java.util.ArrayList;
import java.util.List;

import static com.pockyl.handson_fishing.gametest.FightTests.check;

/** What an angler is told: nothing one landing or one fish let go has to say hides the rest, and no hint is lost. */
@GameTestHolder(HandsOnFishing.MOD_ID)
@PrefixGameTestTemplate(false)
public final class NewsTests {
    private static final String MESSAGE = "message." + HandsOnFishing.MOD_ID + ".";
    private static final String HINT = "hint." + HandsOnFishing.MOD_ID + ".";

    private NewsTests() {
    }

    /** What the player was sent since the last look: the keys of the lines on the action bar, and of those in the chat. */
    private record Said(List<String> bar, List<String> chat) {
        static Said to(ServerPlayer player) {
            Said said = new Said(new ArrayList<>(), new ArrayList<>());
            EmbeddedChannel channel = (EmbeddedChannel) player.connection.getConnection().channel();
            for (Object sent = channel.readOutbound(); sent != null; sent = channel.readOutbound()) {
                if (sent instanceof ClientboundSystemChatPacket line && line.content().getContents() instanceof TranslatableContents words) {
                    (line.overlay() ? said.bar : said.chat).add(words.getKey());
                }
            }
            return said;
        }
    }

    /** One landing brings a level and a kind new to the journal: the chat tells the level, the bar the kind. */
    @GameTest(template = "pool", timeoutTicks = 40)
    public static void levelHidesNoNewKind(GameTestHelper helper) {
        ServerPlayer player = (ServerPlayer) Anglers.onBank(helper, true);
        AnglerProgress.of(player).setXp(AnglerProgress.xpFor(2) - 1);
        // The journal's wants grow with the fish mods installed: they are not what is tested.
        AnglerProgress.of(player).passGates(2);
        Said.to(player);
        CatchWeights.landed(player, new ItemStack(Items.COD), new CatchWeights.Weighed(5.0D, 0.3D, false, 2, false));
        Said said = Said.to(player);
        check(helper, AnglerProgress.of(player).level() > 1, "the catch brought a level");
        check(helper, said.chat().contains(MESSAGE + "level_up") && said.bar().contains(MESSAGE + "new_kind"), "both are told: " + said);
        leave(helper, player);
    }

    /** A giant of a known kind that is no record tells what it paid. */
    @GameTest(template = "pool", timeoutTicks = 40)
    public static void giantTellsItsExperience(GameTestHelper helper) {
        ServerPlayer player = (ServerPlayer) Anglers.onBank(helper, true);
        double giant = Catches.maxWeight(Items.COD) * 2.0D;
        CatchWeights.landed(player, new ItemStack(Items.COD), new CatchWeights.Weighed(giant * 1.5D, 3.0D, true, 5, false));
        Said.to(player);
        CatchWeights.landed(player, new ItemStack(Items.COD), new CatchWeights.Weighed(giant, 2.0D, true, 5, false));
        Said said = Said.to(player);
        check(helper, said.chat().contains(MESSAGE + "giant") && said.bar().contains(MESSAGE + "xp"), "a giant and its experience: " + said);
        leave(helper, player);
    }

    /** A small fish let go says why it paid nothing; a good one pays, and a level it brings is announced; in creative it pays once. */
    @GameTest(template = "pool", timeoutTicks = 40, batch = "letting_go")
    public static void lettingGoAnswers(GameTestHelper helper) {
        Anglers.pour(helper);
        ServerPlayer player = (ServerPlayer) Anglers.onBank(helper, true);
        // The test server's world is a creative one: there the fish stays in hand.
        player.setGameMode(GameType.SURVIVAL);
        player.setShiftKeyDown(true);
        AnglerProgress.of(player).add(Items.COD, 5.0D, 2, 2, false);
        int marks = AnglerProgress.xpFor(2) - 1;
        AnglerProgress.of(player).setXp(marks);
        AnglerProgress.of(player).passGates(2);
        Said.to(player);
        letGo(player, 0.3D);
        Said said = Said.to(player);
        check(helper, player.getMainHandItem().isEmpty() && AnglerProgress.of(player).xp() == marks, "a small fish swims off and pays nothing");
        check(helper, said.bar().equals(List.of(MESSAGE + "released.small")), "it is answered: " + said);

        letGo(player, 0.9D);
        said = Said.to(player);
        check(helper, AnglerProgress.of(player).level() == 2, "a good fish let go brought the level: " + AnglerProgress.of(player).xp());
        check(helper, said.bar().equals(List.of(MESSAGE + "released")) && said.chat().contains(MESSAGE + "level_up"), "both are told: " + said);

        player.getAbilities().instabuild = true;
        letGo(player, 0.9D);
        int paid = AnglerProgress.of(player).xp();
        Said.to(player);
        CommonHooks.onItemRightClick(player, InteractionHand.MAIN_HAND);
        said = Said.to(player);
        check(helper, AnglerProgress.of(player).xp() == paid && said.bar().equals(List.of(MESSAGE + "released.again")), "kept in hand it pays once: " + said);
        Anglers.clearFish(helper);
        leave(helper, player);
    }

    /** A cod of this share of its kind's largest let go over the pool with Shift and use. */
    private static void letGo(ServerPlayer player, double share) {
        ItemStack fish = new ItemStack(Items.COD);
        Catches.write(fish, Catches.maxWeight(Items.COD) * share, share, false);
        player.setItemInHand(InteractionHand.MAIN_HAND, fish);
        CommonHooks.onItemRightClick(player, InteractionHand.MAIN_HAND);
    }

    /**
     * Two hints told for later are shown one after the other, each long enough to read, and count as told only then. One still waiting
     * when the player leaves is shown once they are back.
     */
    @GameTest(template = "pool", timeoutTicks = 400)
    public static void waitingHintsAllShow(GameTestHelper helper) {
        ServerPlayer player = (ServerPlayer) Anglers.onBank(helper, true);
        Said.to(player);
        check(helper, Hints.tell(player, Hints.LANDED, 5) && Hints.tell(player, Hints.CAST_FAR, 5), "two hints for later");
        check(helper, !AnglerProgress.of(player).did("hint_" + Hints.LANDED), "not told before it is shown");
        List<String> shown = new ArrayList<>();
        int[] at = {0, 0, 0};
        int[] tick = {0};
        helper.onEachTick(() -> {
            tick[0]++;
            Hints.onTick(new PlayerTickEvent.Post(player));
            for (String hint : Said.to(player).bar()) {
                at[Math.min(shown.size(), 2)] = tick[0];
                shown.add(hint);
            }
            if (tick[0] == 100) {
                check(helper, shown.equals(List.of(HINT + Hints.LANDED, HINT + Hints.CAST_FAR)), "both are shown: " + shown);
                check(helper, at[1] - at[0] >= Hints.READ, "each can be read: " + at[0] + ", " + at[1]);
                check(helper, AnglerProgress.of(player).did("hint_" + Hints.CAST_FAR), "shown, it counts as told");
                Hints.tell(player, Hints.JOURNAL, 20);
                Hints.onLogout(new PlayerEvent.PlayerLoggedOutEvent(player));
            } else if (tick[0] == 180) {
                check(helper, shown.size() == 2, "nothing is shown to one who left: " + shown);
                Hints.onLogin(new PlayerEvent.PlayerLoggedInEvent(player));
            } else if (tick[0] == 300) {
                check(helper, shown.size() == 3 && shown.get(2).equals(HINT + Hints.JOURNAL), "back, they are told: " + shown);
                check(helper, !Hints.tell(player, Hints.JOURNAL, 20), "and once only");
                leave(helper, player);
            }
        });
    }

    private static void leave(GameTestHelper helper, ServerPlayer player) {
        helper.getLevel().getServer().getPlayerList().remove(player);
        helper.succeed();
    }
}
