package com.pockyl.handson_fishing.tackle;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.animal.AbstractFish;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.angler.AnglerNetwork;

import java.util.ArrayList;
import java.util.List;

/**
 * A fish that swam in for a bait leaves when the line does, before it is hooked: it turns from the float and swims off away from
 * the angler, diving, half as fast again as it came, and is gone once 8 blocks off or out of the angler's sight, at most 4 seconds
 * later, a few bubbles where it went under. No pop and no smoke: from the bank it simply swims out of view. Until it is gone it
 * cannot be hurt and drops nothing ({@link FishByHand}).
 */
public final class LeavingFish {
    /** Blocks a tick: half as fast again as a fish coming to the bait. */
    private static final double SPEED = 0.2D;
    private static final double DIVE = 0.04D;
    private static final double FAR = 8.0D;
    public static final int MOST_TICKS = 80;
    /** Ticks it is seen turning away at least, before it may be gone out of sight. */
    private static final int TURN_TICKS = 5;
    /** The cosine of how far off the angler's look a fish is still in sight. */
    private static final double SIGHT = 0.5D;

    private static final List<LeavingFish> LEAVING = new ArrayList<>();

    private final LiveFish fish;
    private final Vec3 start;
    private final Vec3 away;
    @Nullable
    private final Player angler;
    private int ticks;

    private LeavingFish(LiveFish fish, Vec3 away, @Nullable Player angler) {
        this.fish = fish;
        this.start = fish.position();
        this.away = away;
        this.angler = angler;
    }

    /**
     * {@code fish} leaves, away from {@code angler} (from the hook {@code from} without one); clients keep drawing it at
     * {@code scale}.
     */
    static void start(LiveFish fish, @Nullable Player angler, Vec3 from, float scale) {
        Vec3 away = fish.position().subtract(angler != null ? angler.position() : from).multiply(1.0D, 0.0D, 1.0D);
        away = away.lengthSqr() < 1.0E-4D ? new Vec3(1.0D, 0.0D, 0.0D) : away.normalize();
        LEAVING.add(new LeavingFish(fish, away, angler));
        AnglerNetwork.fishSize(fish.entity(), scale, MOST_TICKS + 10);
    }

    /** The server stopped: the fish swimming off are gone with its levels. */
    public static void clear() {
        LEAVING.clear();
    }

    public static void onTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && !LEAVING.isEmpty()) {
            LEAVING.removeIf(LeavingFish::tick);
        }
    }

    /** One tick of swimming off; true once it is gone. */
    private boolean tick() {
        if (!fish.alive()) {
            return true;
        }
        ticks++;
        AbstractFish entity = fish.entity();
        boolean deeper = LiveFish.water(entity.level(), entity.position().add(0.0D, -0.6D, 0.0D));
        fish.swimAlong(away.scale(SPEED).add(0.0D, deeper ? -DIVE : 0.0D, 0.0D));
        if (ticks < MOST_TICKS && entity.position().distanceTo(start) < FAR && (ticks < TURN_TICKS || seen())) {
            return false;
        }
        if (entity.level() instanceof ServerLevel level) {
            level.sendParticles(ParticleTypes.BUBBLE, entity.getX(), entity.getY() + 0.2D, entity.getZ(), 6, 0.25D, 0.15D, 0.25D, 0.02D);
        }
        entity.discard();
        return true;
    }

    /** Whether the angler still sees the fish: alive, near, looking its way, nothing solid between. */
    private boolean seen() {
        AbstractFish entity = fish.entity();
        if (angler == null || !angler.isAlive() || angler.isRemoved() || angler.level() != entity.level()) {
            return false;
        }
        Vec3 to = entity.getEyePosition().subtract(angler.getEyePosition());
        return to.lengthSqr() > 1.0E-4D && angler.getLookAngle().dot(to.normalize()) > SIGHT && angler.hasLineOfSight(entity);
    }
}
