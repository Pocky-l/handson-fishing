package com.pockyl.handson_fishing.rod;

import net.minecraft.world.entity.player.Player;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Keeps a rod from casting again by itself after a fish: use held to reel repeats every 4 ticks, so when the fish is landed or
 * the line snaps the next repeat would cast at once. Until the button has been let go (no use for a little longer than a
 * repeat) the rod does not cast. The same on the server and on each client, per player.
 */
public final class CastGuard {
    /** Ticks without a use that count as the button let go: a held use repeats every 4. */
    private static final long RELEASE = 6L;
    private static final Map<Player, Long> UNTIL = Collections.synchronizedMap(new WeakHashMap<>());

    private CastGuard() {
    }

    /** The fish is over: the button the angler may still hold must be let go before the next cast. */
    public static void block(Player player) {
        UNTIL.put(player, player.level().getGameTime() + RELEASE);
    }

    /** Whether this use is the held button still repeating after a fish; it keeps the guard up while it repeats. */
    public static boolean held(Player player) {
        Long until = UNTIL.get(player);
        long now = player.level().getGameTime();
        if (until == null || now > until) {
            UNTIL.remove(player);
            return false;
        }
        UNTIL.put(player, now + RELEASE);
        return true;
    }
}
