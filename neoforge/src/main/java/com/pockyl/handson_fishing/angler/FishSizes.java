package com.pockyl.handson_fishing.angler;

import java.util.HashMap;
import java.util.Map;

/**
 * On a client: how big each fish at a hook is drawn, by entity id, as its bobber said this tick. A fish no bobber spoke of for a
 * moment (let go, landed) is drawn at its own size again, but one leaving the bait with the line keeps its size until it is gone.
 */
public final class FishSizes {
    private static final Map<Integer, Size> SIZES = new HashMap<>();
    /** Fish leaving the bait with the line gone: their size kept a few seconds, by the clock (no bobber speaks of them). */
    private static final Map<Integer, Held> HELD = new HashMap<>();

    private record Held(float scale, long untilNanos) {
    }

    private record Size(float scale, long at) {
    }

    private FishSizes() {
    }

    public static void mark(int fishId, float scale, long gameTime) {
        if (fishId >= 0) {
            SIZES.put(fishId, new Size(scale, gameTime));
        }
    }

    /** A fish swimming off on its own keeps {@code scale} for {@code ticks}. */
    public static void hold(int fishId, float scale, int ticks) {
        HELD.put(fishId, new Held(scale, System.nanoTime() + ticks * 50_000_000L));
    }

    /** The fish's scale, 1 when no bobber holds it. */
    public static float of(int fishId, long gameTime) {
        Size size = SIZES.get(fishId);
        if (size != null && gameTime - size.at() <= 5L) {
            return size.scale();
        }
        if (size != null) {
            SIZES.remove(fishId);
        }
        Held held = HELD.get(fishId);
        if (held == null) {
            return 1.0F;
        }
        if (System.nanoTime() > held.untilNanos()) {
            HELD.remove(fishId);
            return 1.0F;
        }
        return held.scale();
    }

    /** Drops the sizes no bobber spoke of lately and the held ones past their time: landed fish are never asked for again. */
    public static void prune(long gameTime) {
        SIZES.values().removeIf(size -> gameTime - size.at() > 5L || size.at() > gameTime);
        long now = System.nanoTime();
        HELD.values().removeIf(held -> now > held.untilNanos());
    }

    /** A new world or level: its entity ids mean other fish. */
    public static void clear() {
        SIZES.clear();
        HELD.clear();
    }
}
