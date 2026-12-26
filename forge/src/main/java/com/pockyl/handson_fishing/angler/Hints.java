package com.pockyl.handson_fishing.angler;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.Config;
import com.pockyl.handson_fishing.HandsOnFishing;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The few things the first casts teach, each told once per player on the action bar at the moment it is true: a cast without
 * bait, the first fish hooked, a bite missed, a fish too strong for the rod, a monster only the strongest rods hold, the first fish landed, a fish lost by
 * forcing the line or by leaving it slack, a float dropped by the bank, a fish worth letting go, why
 * bites are slow. Never a list up front; the world's config can turn them off.
 */
public final class Hints {
    public static final String NO_BAIT = "no_bait";
    public static final String MISSED = "missed";
    /** The first fish hooked: the use button reels, the red line wants it let go. Tracked hands have {@link #SLACK} and {@link #TIGHT}. */
    public static final String REEL = "reel";
    public static final String TOO_STRONG = "too_strong";
    /** A fish shy of the tackle darted off from the bait: stealth scares fewer. */
    public static final String SHY = "shy";
    public static final String MONSTER = "monster";
    /** The monster's hint without Aquaculture, which has no neptunium blank. */
    public static final String MONSTER_ALONE = "monster_alone";
    public static final String LANDED = "landed";
    public static final String TORN = "torn";
    public static final String THROWN = "thrown";
    /** The first run across the line: the rod is laid over the other way to turn the fish. */
    public static final String SIDE = "side";
    public static final String CAST_FAR = "cast_far";
    /** The first rod blank brought the Angler's Journal: where it went and what it is for. */
    public static final String JOURNAL = "journal";
    /** A fish hit the spoon: a held button does not hook it, a fresh click does. */
    public static final String SPOON_HIT = "spoon_hit";
    /** The first fish worth letting go: how, and that it pays. */
    public static final String LET_GO = "let_go";
    /** A long wait: a short pull of the line brings a fish sooner. */
    public static final String TWITCH = "twitch";
    /** Why bites are slow here: no open sky over the float, or water too small for a fish. */
    public static final String ROOF = "roof";
    public static final String TINY_WATER = "tiny_water";
    /** Tracked hands (VR) alone hear these: the line lies slack, it is about to tear, the rod was raised before the fish bit. */
    public static final String SLACK = "slack.vr";
    public static final String TIGHT = "tight.vr";
    public static final String EARLY = "early.vr";
    /** A landed fish's hint waits until the catch's own line on the action bar has been read. */
    public static final int AFTER_CATCH = 60;
    /** Ticks a line stays on the action bar. */
    public static final int READ = 60;
    /** What a hint told is marked by in the player's record. */
    private static final String TOLD = "hint_";

    /** Ticks after joining until a hint still owed from the last time is shown. */
    private static final int AFTER_JOIN = 100;

    /** What waits for each player's action bar, and until when the line on it is being read. */
    private static final Map<UUID, Bar> BARS = new HashMap<>();

    private static final class Bar {
        final List<Waiting> waiting = new ArrayList<>();
        long free;
    }

    /** A line for the action bar, not before game time {@code at}; {@code hint} its name, null for a plain message. */
    private record Waiting(@Nullable String hint, Component text, long at) {
    }

    private Hints() {
    }

    /** Tells {@code player} the hint now, if they were never told it; true when it is told. */
    public static boolean tell(@Nullable Player player, String hint) {
        return tell(player, hint, 0);
    }

    /** Tells {@code player} the hint now, told before or not; true when hints are on. */
    public static boolean say(@Nullable Player player, String hint) {
        if (!(player instanceof ServerPlayer angler) || !Config.hints()) {
            return false;
        }
        if (!tell(player, hint)) {
            show(angler, text(hint));
        }
        return true;
    }

    /**
     * Tells {@code player} the hint {@code delay} ticks from now, if they were never told it; true when it is told. Hints told later
     * wait for each other and for the line on the bar to be read. One counts as told once it is shown: until then the player's
     * record owes it, also over a logout.
     */
    public static boolean tell(@Nullable Player player, String hint, int delay) {
        if (!(player instanceof ServerPlayer angler) || !Config.hints()) {
            return false;
        }
        AnglerProgress progress = AnglerProgress.of(angler);
        if (progress.did(TOLD + hint) || progress.owes(hint)) {
            return false;
        }
        if (delay <= 0) {
            progress.first(TOLD + hint);
            show(angler, text(hint));
        } else {
            progress.owe(hint);
            queue(angler, new Waiting(hint, text(hint), angler.level().getGameTime() + delay));
        }
        return true;
    }

    /**
     * Shows {@code player} a line that is no hint (told each time, whatever the setting) {@code delay} ticks from now. What a catch says
     * goes through here too, so a waiting hint lets it be read.
     */
    public static void message(@Nullable Player player, Component text, int delay) {
        if (player instanceof ServerPlayer angler) {
            if (delay <= 0) {
                show(angler, text);
            } else {
                queue(angler, new Waiting(null, text, angler.level().getGameTime() + delay));
            }
        }
    }

    public static void onTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || BARS.isEmpty() || !(event.player instanceof ServerPlayer player)) {
            return;
        }
        Bar bar = BARS.get(player.getUUID());
        long now = player.level().getGameTime();
        if (bar == null || now < bar.free) {
            return;
        }
        if (bar.waiting.isEmpty()) {
            BARS.remove(player.getUUID());
            return;
        }
        for (int i = 0; i < bar.waiting.size(); i++) {
            Waiting next = bar.waiting.get(i);
            if (now < next.at()) {
                continue;
            }
            bar.waiting.remove(i--);
            if (next.hint() == null || due(player, next.hint())) {
                show(player, next.text());
                return;
            }
        }
    }

    /** Whether the hint is still owed and wanted; it is owed no more, and counts as told when it is wanted. */
    private static boolean due(ServerPlayer player, String hint) {
        AnglerProgress progress = AnglerProgress.of(player);
        return progress.paid(hint) && Config.hints() && progress.first(TOLD + hint);
    }

    /** Hints owed when the player left, or the server stopped, are told now. */
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            BARS.remove(player.getUUID());
            for (String hint : AnglerProgress.of(player).owed()) {
                queue(player, new Waiting(hint, text(hint), player.level().getGameTime() + AFTER_JOIN));
            }
        }
    }

    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        BARS.remove(event.getEntity().getUUID());
    }

    /** The server stopped: nothing of it waits for the players of the next. */
    public static void clear() {
        BARS.clear();
    }

    private static void queue(ServerPlayer player, Waiting line) {
        BARS.computeIfAbsent(player.getUUID(), id -> new Bar()).waiting.add(line);
    }

    private static void show(ServerPlayer player, Component text) {
        BARS.computeIfAbsent(player.getUUID(), id -> new Bar()).free = player.level().getGameTime() + READ;
        player.displayClientMessage(text, true);
    }

    private static Component text(String hint) {
        String key = "hint." + HandsOnFishing.MOD_ID + "." + hint;
        return switch (hint) {
            case REEL, TWITCH -> Component.translatable(key, HandsOnFishing.useKey());
            case LET_GO -> Component.translatable(key, HandsOnFishing.sneakKey());
            default -> Component.translatable(key);
        };
    }
}
