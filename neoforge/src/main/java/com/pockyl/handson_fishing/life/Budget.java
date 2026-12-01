package com.pockyl.handson_fishing.life;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Where fish live and how much of it a level shows at once: only within sight of a player, at most a few surface cues a tick and
 * one leap in two seconds, so a big lake never fills with rings.
 */
public final class Budget {
    /** How far from a player fish still live (and their cues are still sent), blocks. */
    public static final double RANGE = 32.0D;
    private static final int SURFACE_A_TICK = 3;
    private static final int LEAP_EVERY = 40;

    private static final Map<ServerLevel, Budget> LEVELS = new WeakHashMap<>();

    private long tick = -1L;
    private int surface;
    private long nextLeap;

    private Budget() {
    }

    /** Whether a player is near enough to see it: spectators too, they watch. */
    public static boolean watched(ServerLevel level, Vec3 at) {
        for (ServerPlayer player : level.players()) {
            if (!player.isRemoved() && player.distanceToSqr(at) < RANGE * RANGE) {
                return true;
            }
        }
        return false;
    }

    /** Takes one of this tick's surface cues (a gulp, bubbles bursting); false when they are used up. */
    static boolean surface(ServerLevel level) {
        Budget budget = of(level);
        if (budget.surface >= SURFACE_A_TICK) {
            return false;
        }
        budget.surface++;
        return true;
    }

    /** Whether a leap may start now. */
    static boolean leapReady(ServerLevel level) {
        return level.getGameTime() >= of(level).nextLeap;
    }

    /** A leap starts: the next waits. */
    static void leap(ServerLevel level) {
        of(level).nextLeap = level.getGameTime() + LEAP_EVERY;
    }

    private static Budget of(ServerLevel level) {
        Budget budget = LEVELS.computeIfAbsent(level, any -> new Budget());
        long now = level.getGameTime();
        if (budget.tick != now) {
            budget.tick = now;
            budget.surface = 0;
        }
        return budget;
    }
}
