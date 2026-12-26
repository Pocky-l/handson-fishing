package com.pockyl.handson_fishing.tackle;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.rod.RodItem;
import com.pockyl.handson_fishing.rod.RodParts;
import com.pockyl.handson_fishing.port.Clamp;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Who has which tackle out, on each side: the server's tackles by their angler, and a client's by the angler each was cast by.
 * This is what tells the rod, the hands and the hand curves that a line is out; vanilla's {@code player.fishing} is never set,
 * so no other mod takes our tackle for a hook. It is also the one place a cast ends because of its angler: the rod it was cast
 * from out of the hands, the angler too far, in another dimension, dead or gone.
 */
public final class AnglerLink {
    /** Vanilla's reach of a line: further from the angler than this, the cast ends. */
    private static final double MAX_DISTANCE = 32.0D;

    private static final Map<UUID, TackleEntity> SERVER = new HashMap<>();
    private static final Map<UUID, TackleEntity> CLIENT = new HashMap<>();
    /** The game time each angler's last line on the server came in; forgotten once a cast is charged in full after it. */
    private static final Map<UUID, Long> ENDED = new HashMap<>();

    private AnglerLink() {
    }

    /** The tackle {@code player} has out on their side, or null. */
    @Nullable
    public static TackleEntity of(@Nullable Player player) {
        if (player == null) {
            return null;
        }
        TackleEntity tackle = map(player.level().isClientSide()).get(player.getUUID());
        if (tackle == null || tackle.isRemoved() || tackle.level() != player.level()) {
            return null;
        }
        return tackle;
    }

    /** Whether {@code player} has a line out. */
    public static boolean fishing(@Nullable Player player) {
        return of(player) != null;
    }

    /** Every tackle a client knows, for its looks and cues. */
    public static List<TackleEntity> clientTackles() {
        return new ArrayList<>(CLIENT.values());
    }

    /** The server's tackle that leads {@code fish} (to the bait or on the hook), or null. */
    @Nullable
    public static TackleEntity leading(Entity fish) {
        for (TackleEntity tackle : SERVER.values()) {
            if (!tackle.isRemoved() && tackle.level() == fish.level() && tackle.fishId() == fish.getId()) {
                return tackle;
            }
        }
        return null;
    }

    static void link(TackleEntity tackle, UUID angler) {
        TackleEntity before = map(tackle.level().isClientSide()).put(angler, tackle);
        if (before != null && before != tackle && !before.level().isClientSide() && !before.isRemoved()) {
            // One line per angler: a second cast takes the first back.
            before.discard();
        }
    }

    static void unlink(TackleEntity tackle, @Nullable UUID angler) {
        if (angler == null) {
            return;
        }
        map(tackle.level().isClientSide()).remove(angler, tackle);
        if (!tackle.level().isClientSide()) {
            long now = tackle.level().getGameTime();
            ENDED.values().removeIf(ended -> now - ended > Cast.FULL);
            ENDED.put(angler, now);
        }
    }

    /** A client left its world: none of its tackles is out any more. */
    public static void clearClient() {
        CLIENT.clear();
    }

    /**
     * Forgets the client's tackles that are gone or in another level than {@code level}: a level left by a dimension change
     * drops its entities without removing them, and a tackle kept here would keep that level in memory.
     */
    public static void pruneClient(Level level) {
        if (!CLIENT.isEmpty()) {
            CLIENT.values().removeIf(tackle -> tackle.isRemoved() || tackle.level() != level);
        }
    }

    /** The server stopped: no tackle of it is out any more, and none may keep its levels in memory. */
    public static void clearServer() {
        SERVER.clear();
        ENDED.clear();
    }

    /** Ticks since {@code player}'s last line on the server came in: no cast can have been held back longer. */
    static int sinceLine(Player player) {
        Long ended = ENDED.get(player.getUUID());
        return ended == null ? Cast.FULL : (int) Clamp.clamp(player.level().getGameTime() - ended, 0L, Cast.FULL);
    }

    // ---- A catch out of the water is its angler's, whatever becomes of them ----

    /**
     * A catch in the lift whose angler died, went to another dimension or was taken far off is landed for them. Looked at here and
     * not left to the tackle's own tick: where no player is left, nothing ticks, and its chunk unloads with it.
     */
    public static void onTick(ServerTickEvent.Post event) {
        if (!SERVER.isEmpty()) {
            for (TackleEntity tackle : List.copyOf(SERVER.values())) {
                if (!reaches(tackle, tackle.angler())) {
                    landLifted(tackle);
                }
            }
        }
    }

    /** The angler logs out: the event comes before they are saved, so what hangs on their hook is saved with them. */
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        landLifted(SERVER.get(event.getEntity().getUUID()));
    }

    /** The server stops and saves its players right after this, not always once more as each leaves. */
    public static void onStopping(ServerStoppingEvent event) {
        List.copyOf(SERVER.values()).forEach(AnglerLink::landLifted);
    }

    /** The tackle's end lands what is in the lift ({@link TackleEntity#remove}). */
    private static void landLifted(@Nullable TackleEntity tackle) {
        if (tackle != null && !tackle.isRemoved() && tackle.state() == TackleState.LIFT) {
            tackle.discard();
        }
    }

    /** {@code level} is unloaded: its tackles are gone with it. */
    public static void forgetLevel(Level level) {
        SERVER.values().removeIf(tackle -> tackle.level() == level);
        CLIENT.values().removeIf(tackle -> tackle.level() == level);
    }

    /**
     * Whether the cast may go on for {@code angler}; ends it (discarded) when not. Out of the water with a catch on (the lift) the
     * catch is theirs even with another item in hand.
     */
    static boolean keeps(TackleEntity tackle, @Nullable Player angler) {
        boolean keeps = reaches(tackle, angler) && (tackle.state() == TackleState.LIFT || !castRod(tackle, angler).isEmpty());
        if (!keeps && !tackle.isRemoved()) {
            tackle.discard();
        }
        return keeps;
    }

    /** Whether {@code angler} is there, alive, and near enough for a line. */
    private static boolean reaches(TackleEntity tackle, @Nullable Player angler) {
        return angler != null && !angler.isRemoved() && angler.isAlive() && angler.level() == tackle.level()
                && tackle.distanceToSqr(angler) <= MAX_DISTANCE * MAX_DISTANCE;
    }

    /**
     * The rod in {@code angler}'s hands the line was cast from: one with the same parts (another rod taken in hand takes the line in, as
     * its own line is not the one out), of two alike the one in the hand that cast. Empty when neither hand holds it.
     */
    static ItemStack castRod(TackleEntity tackle, Player angler) {
        RodParts parts = RodParts.of(tackle.rod());
        if (parts == null) {
            return ItemStack.EMPTY;
        }
        InteractionHand by = tackle.castHand();
        ItemStack rod = angler.getItemInHand(by);
        if (parts.equals(RodParts.of(rod))) {
            return rod;
        }
        rod = angler.getItemInHand(by == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
        return parts.equals(RodParts.of(rod)) ? rod : ItemStack.EMPTY;
    }

    /** The rod that fishes with {@code tackle}: the one it was cast from, else any of ours in hand; empty for none. */
    static ItemStack rodOf(TackleEntity tackle, Player angler) {
        ItemStack cast = castRod(tackle, angler);
        return cast.isEmpty() ? rodInHand(angler) : cast;
    }

    /** The hand that holds one of our rods, the main hand first; null for none. */
    @Nullable
    public static InteractionHand rodHand(Player player) {
        if (player.getMainHandItem().getItem() instanceof RodItem) {
            return InteractionHand.MAIN_HAND;
        }
        return player.getOffhandItem().getItem() instanceof RodItem ? InteractionHand.OFF_HAND : null;
    }

    /** The rod in {@code player}'s hands, or empty. */
    public static ItemStack rodInHand(Player player) {
        InteractionHand hand = rodHand(player);
        return hand == null ? ItemStack.EMPTY : player.getItemInHand(hand);
    }

    private static Map<UUID, TackleEntity> map(boolean client) {
        return client ? CLIENT : SERVER;
    }
}
