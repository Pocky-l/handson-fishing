package com.pockyl.handson_fishing.life;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Which players fish shy away from, as real fish do: one moving about on the bank scares them off (vanilla's fish flee every
 * player in sight), one who stands still or creeps along sneaking does not, so a quiet angler sees fish come near, nose about and
 * take thrown bread. One running along the water's edge sends them darting off.
 */
public final class Calm {
    /** Ticks after a player last moved that fish still take them for moving. */
    private static final long STILL = 40L;
    /** How far a step must go to count as moving, blocks a tick. */
    private static final double STEP = 0.04D;
    /** How near the water a running player frightens fish, blocks, and how often it is looked at, ticks. */
    static final double STOMP = 4.5D;
    static final int STOMP_EVERY = 4;

    private static final Map<Player, Vec3> WAS = new WeakHashMap<>();
    private static final Map<Player, Long> MOVED = new WeakHashMap<>();

    private Calm() {
    }

    /** Notes who moved this tick; a player running along the bank frightens the fish by it. */
    static void tick(ServerLevel level, ServerPlayer player, long now, int fright) {
        Vec3 was = WAS.put(player, player.position());
        if (was != null && was.distanceToSqr(player.position()) > STEP * STEP) {
            MOVED.put(player, now);
        }
        if (now % STOMP_EVERY == player.getId() % STOMP_EVERY && player.isSprinting() && player.onGround() && !player.isInWater()) {
            Startle.at(level, player.position(), STOMP, fright, null);
        }
    }

    /** Whether fish flee {@code entity} on sight: anything but a player standing still or sneaking. */
    public static boolean scares(LivingEntity entity) {
        if (!EntitySelector.NO_SPECTATORS.test(entity)) {
            return false;
        }
        if (!(entity instanceof Player player)) {
            return true;
        }
        if (player.isCrouching()) {
            return false;
        }
        Long moved = MOVED.get(player);
        return moved != null && player.level().getGameTime() - moved < STILL;
    }
}
