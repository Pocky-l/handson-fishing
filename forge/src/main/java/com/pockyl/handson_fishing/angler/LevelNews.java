package com.pockyl.handson_fishing.angler;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.HandsOnFishing;

import java.util.List;

/**
 * What new experience did for the angler's level, however it was earned (a fish landed, a fish let go): told in the chat, so the
 * action bar stays free for the fish itself.
 */
public final class LevelNews {
    private static final String MESSAGE = "message." + HandsOnFishing.MOD_ID + ".";

    private LevelNews() {
    }

    /**
     * Tells {@code player} the level their experience just brought and what it opens, or what the journal still wants of them for a
     * level whose mark they just passed. {@code levelBefore}, {@code xpBefore}: as they were before that experience.
     */
    public static void tell(ServerPlayer player, int levelBefore, int xpBefore) {
        AnglerProgress progress = AnglerProgress.of(player);
        int level = progress.level();
        if (level > levelBefore) {
            player.displayClientMessage(Component.translatable(MESSAGE + "level_up", level,
                    Component.translatable("rank." + HandsOnFishing.MOD_ID + "." + level)).withStyle(ChatFormatting.AQUA), false);
            Component opens = opens(levelBefore, level);
            if (opens != null) {
                player.displayClientMessage(opens.copy().withStyle(ChatFormatting.GRAY), false);
            }
            player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS,
                    0.5F, 1.2F);
        }
        gate(player, progress, level + 1, xpBefore);
    }

    /**
     * The experience just passed a level's mark but the journal's gate keeps it shut: the angler is told what it wants, once,
     * as the mark is passed.
     */
    private static void gate(ServerPlayer player, AnglerProgress progress, int next, int xpBefore) {
        if (next > AnglerProgress.MAX_LEVEL || xpBefore >= AnglerProgress.xpFor(next) || progress.xp() < AnglerProgress.xpFor(next)) {
            return;
        }
        List<LevelGates.Need> needs = LevelGates.missing(progress, next);
        if (!needs.isEmpty()) {
            player.displayClientMessage(Component.translatable(MESSAGE + "gate", next, LevelGates.text(needs.get(0)))
                    .withStyle(ChatFormatting.GRAY), false);
        }
    }

    /** What a new level lets come that did not before: bigger kinds, or giants; else bigger fish of every kind. */
    @Nullable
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
