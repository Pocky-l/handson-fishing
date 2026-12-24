package com.pockyl.handson_fishing.tackle;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import com.pockyl.handson_fishing.Config;
import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.angler.AnglerNetwork;
import com.pockyl.handson_fishing.angler.AnglerProgress;
import com.pockyl.handson_fishing.angler.Catches;
import com.pockyl.handson_fishing.angler.Fillets;
import com.pockyl.handson_fishing.angler.FishGuide;
import com.pockyl.handson_fishing.angler.Hints;
import com.pockyl.handson_fishing.angler.LevelGates;

import java.util.List;
import java.util.Locale;

/**
 * A landed fish: it keeps the weight it was fought with (in Aquaculture's own tag, so its tooltip and fish mounts read it) and our
 * stars, and the angler's record and experience grow. A giant, a kind new to the journal and a new level are told.
 */
public final class CatchWeights {
    private static final String MESSAGE = "message." + HandsOnFishing.MOD_ID + ".";
    /** Under this freshness a catch's line says its kind is tired of the angler. */
    private static final double TIRED = 0.5D;

    private CatchWeights() {
    }

    /**
     * A landed fish: its weight, its share of its kind's largest (over 1 for a giant), the power it fought with, and whether an
     * angler let it go before.
     */
    public record Weighed(double weight, double share, boolean giant, int power, boolean again) {
        public int stars() {
            return Catches.stars(share, giant);
        }
    }

    /**
     * {@code fish} was landed by {@code angler}, weighed as it was fought: the weight goes on the stack (with the setting on), the
     * angler's journal and experience take it, and a giant, a new kind, a record or a new level are told. Before it goes into the
     * inventory.
     */
    public static void landed(Player angler, ItemStack fish, Weighed weighed) {
        if (Config.trophyWeights()) {
            Catches.write(fish, weighed.weight(), weighed.share(), weighed.giant());
        }
        if (!(angler instanceof ServerPlayer player)) {
            return;
        }
        Component name = FishGuide.name(fish);
        String pounds = String.format(Locale.ROOT, "%.1f", weighed.weight());
        AnglerProgress progress = AnglerProgress.of(player);
        long time = player.level().getGameTime();
        double length = weighed.giant() ? CatchRoll.length(fish.getItem(), weighed.weight()) : 0.0D;
        if (weighed.again()) {
            // The journal knows this one: counted, nothing paid, and letting it go once more pays nothing either.
            Catches.markAgain(fish);
            progress.add(fish.getItem(), weighed.weight(), weighed.stars(), weighed.power(), length, false, time);
            player.displayClientMessage(Component.translatable(MESSAGE + "again", name, pounds), true);
            AnglerNetwork.sync(player);
            return;
        }
        int xpBefore = progress.xp();
        AnglerProgress.Landed landed = progress.add(fish.getItem(), weighed.weight(), weighed.stars(), weighed.power(), length, true, time);
        if (weighed.giant()) {
            player.displayClientMessage(Component.translatable(MESSAGE + "giant", name, pounds)
                    .withStyle(ChatFormatting.GOLD), false);
            player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE,
                    SoundSource.PLAYERS, 0.6F, 1.0F);
        }
        if (landed.levelAfter() > landed.levelBefore()) {
            int level = landed.levelAfter();
            player.displayClientMessage(Component.translatable(MESSAGE + "level_up", level,
                    Component.translatable("rank." + HandsOnFishing.MOD_ID + "." + level)).withStyle(ChatFormatting.AQUA), false);
            Component opens = opens(landed.levelBefore(), level);
            if (opens != null) {
                player.displayClientMessage(opens.copy().withStyle(ChatFormatting.GRAY), false);
            }
            player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS,
                    0.5F, 1.2F);
        } else if (landed.newKind()) {
            // A kind new to the journal: its name and weight, a chime and the journal's page turning as it is written in.
            player.displayClientMessage(Component.translatable(MESSAGE + "new_kind", name, pounds), true);
            chime(player, 1.2F);
            player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS,
                    0.7F, 1.0F);
        } else if (landed.newBest()) {
            // Heavier than any of its kind before: the same, a higher chime answering the first.
            player.displayClientMessage(Component.translatable(MESSAGE + "record", name, pounds)
                    .withStyle(ChatFormatting.YELLOW), true);
            chime(player, 1.2F);
            chime(player, 1.8F);
        } else if (!weighed.giant()) {
            // A plain catch: what it paid, and why it paid little when its kind is tired of the angler.
            Component paid = landed.freshness() < TIRED
                    ? Component.translatable(MESSAGE + "xp_tired", landed.xp(), name)
                    : Component.translatable(MESSAGE + "xp", landed.xp());
            player.displayClientMessage(paid, true);
        }
        gate(player, progress, landed, xpBefore);
        if (Fillets.cut(fish.getItem())) {
            Hints.tell(player, Hints.LANDED, Hints.AFTER_CATCH);
        }
        AnglerNetwork.sync(player);
    }

    /**
     * The experience just passed a level's mark but the journal's gate keeps it shut: the angler is told what it wants, once,
     * as the mark is passed.
     */
    private static void gate(ServerPlayer player, AnglerProgress progress, AnglerProgress.Landed landed, int xpBefore) {
        int next = landed.levelAfter() + 1;
        if (next > AnglerProgress.MAX_LEVEL || xpBefore >= AnglerProgress.xpFor(next) || progress.xp() < AnglerProgress.xpFor(next)) {
            return;
        }
        List<LevelGates.Need> needs = LevelGates.missing(progress, next);
        if (!needs.isEmpty()) {
            player.displayClientMessage(Component.translatable(MESSAGE + "gate", next, LevelGates.text(needs.get(0)))
                    .withStyle(ChatFormatting.GRAY), false);
        }
    }

    private static void chime(ServerPlayer player, float pitch) {
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.PLAYERS,
                0.35F, pitch);
    }

    /** What a new level lets come that did not before: bigger kinds, or giants; else bigger fish of every kind. */
    private static Component opens(int before, int after) {
        if (AnglerProgress.kindLimit(after) > AnglerProgress.kindLimit(before)) {
            return Component.translatable(MESSAGE + (after >= AnglerProgress.BIGGEST_KINDS_LEVEL ? "opens.biggest_kinds" : "opens.big_kinds"));
        }
        if (before < AnglerProgress.GIANT_LEVEL && after >= AnglerProgress.GIANT_LEVEL) {
            return Component.translatable(MESSAGE + "opens.giants");
        }
        return AnglerProgress.sizeShare(after) > AnglerProgress.sizeShare(before) ? Component.translatable(MESSAGE + "opens.bigger") : null;
    }
}
