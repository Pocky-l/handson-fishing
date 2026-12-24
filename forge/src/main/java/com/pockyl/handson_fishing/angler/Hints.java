package com.pockyl.handson_fishing.angler;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.Config;
import com.pockyl.handson_fishing.HandsOnFishing;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The few things the first casts teach, each told once per player on the action bar at the moment it is true: a cast without
 * bait, the first fish hooked, a bite missed, a fish too strong for the rod, a monster only the strongest rods hold, the first fish landed, a fish lost by
 * forcing the line or by leaving it slack, a float dropped by the bank. Never a
 * list up front; the world's config can turn them off.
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
    /** Tracked hands (VR) alone hear these: the line lies slack, it is about to tear, the rod was raised before the fish bit. */
    public static final String SLACK = "slack.vr";
    public static final String TIGHT = "tight.vr";
    public static final String EARLY = "early.vr";
    /** A landed fish's hint waits until the catch's own line on the action bar has been read. */
    public static final int AFTER_CATCH = 60;
    /** Ticks a line stays on the action bar. */
    public static final int READ = 60;

    private static final Map<UUID, Pending> PENDING = new HashMap<>();

    private record Pending(String hint, long at) {
    }

    private Hints() {
    }

    /** Tells {@code player} the hint now, if they were never told it; true when it is told. */
    public static boolean tell(@Nullable Player player, String hint) {
        return tell(player, hint, 0);
    }

    /** Tells {@code player} the hint now, told before or not. */
    public static void say(@Nullable Player player, String hint) {
        if (player instanceof ServerPlayer angler && !tell(player, hint) && Config.hints()) {
            show(angler, hint);
        }
    }

    /** Tells {@code player} the hint {@code delay} ticks from now, if they were never told it; true when it is told. */
    public static boolean tell(@Nullable Player player, String hint, int delay) {
        if (!(player instanceof ServerPlayer angler) || !Config.hints() || !AnglerProgress.of(angler).first("hint_" + hint)) {
            return false;
        }
        if (delay <= 0) {
            show(angler, hint);
        } else {
            PENDING.put(angler.getUUID(), new Pending(hint, angler.level().getGameTime() + delay));
        }
        return true;
    }

    public static void onTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || PENDING.isEmpty() || !(event.player instanceof ServerPlayer player)) {
            return;
        }
        Pending pending = PENDING.get(player.getUUID());
        if (pending != null && player.level().getGameTime() >= pending.at()) {
            PENDING.remove(player.getUUID());
            show(player, pending.hint());
        }
    }

    private static void show(ServerPlayer player, String hint) {
        String key = "hint." + HandsOnFishing.MOD_ID + "." + hint;
        player.displayClientMessage(hint.equals(REEL) ? Component.translatable(key, HandsOnFishing.useKey()) : Component.translatable(key), true);
    }
}
