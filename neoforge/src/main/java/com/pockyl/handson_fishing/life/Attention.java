package com.pockyl.handson_fishing.life;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.pockyl.handson_fishing.tackle.AnglerLink;
import com.pockyl.handson_fishing.tackle.TackleEntity;

/**
 * How much thought a fish gets: the farther from every player and the less in sight, the duller it is, while what a player sees
 * stays alive. A fish never stops swimming at any tier; only how often it picks something new to do and works out its way drops,
 * and the client's smoothing hides that (it gets a fish's place every third tick anyway). Near a player, a float or a hook every
 * fish is a whole mob each tick and thinks every other tick (vanilla's pace). In sight further off it is a whole mob every other
 * tick and thinks every fourth; behind the player's back or far away a whole mob every fourth tick and thinks once a second, and
 * shows only the signs seen from afar (gulps and leaps) while some player looks its way. Between its whole ticks a fish coasts:
 * it keeps its speed through open water and nothing else is worked out (no collisions, no fluid pushing, no air). A fish rises a
 * tier at once and drops one only after two looks.
 */
public final class Attention {
    /** How often a fish of each tier considers new goals, ticks: vanilla's two, then four, then twenty. */
    public enum Tier {
        NEAR(1, 2), SEEN(2, 4), FAR(4, 20);

        /** Ticks between its whole ticks, and between its looks for new goals. */
        final int whole;
        final int every;

        Tier(int whole, int every) {
            this.whole = whole;
            this.every = every;
        }
    }

    /** Within this of a player a fish is near; it stays near until past the second, blocks. */
    private static final double NEAR_IN = 16.0D;
    private static final double NEAR_OUT = 20.0D;
    /** In a player's sight within this a fish is seen; it stays seen until past the second, blocks. */
    private static final double SEEN_IN = 40.0D;
    private static final double SEEN_OUT = 44.0D;
    /** How far a player still makes out a fish's signs on the water, blocks (vanilla tracks fish to 64). */
    private static final double SIGHT = 64.0D;
    /** In sight: within this cosine of the look, about 63 degrees off it, wider than the view so a turn finds them awake. */
    private static final double CONE = 0.45D;
    /** Within this of a float on the water a fish is near: it may come to the bait. */
    private static final double BAIT = 10.0D;
    /** Ticks between looks round, and looks a lower tier must hold before a fish drops to it. */
    private static final int LOOK_EVERY = 10;
    private static final int HOLD = 2;
    /** How far in from a box's faces its corners are tested, blocks: a face lying on a block's face is not in it. */
    private static final double EDGE = 1.0E-3D;

    /** Off: every fish thinks at vanilla's pace and lives within 32 blocks of a player, as before (the benchmark's other side). */
    private static boolean on = true;

    private Attention() {
    }

    public static void set(boolean value) {
        on = value;
    }

    public static boolean on() {
        return on;
    }

    /**
     * Whether the fish considers new goals this tick (the goal selector's full tick); its running goals go on either way. Counted by the
     * fish's own ticks, as vanilla picks a mob's full ticks: by the server's, a fish whose count is off by an odd number never thinks.
     */
    public static boolean thinks(AbstractFish fish) {
        if (!on || !FishMind.has(fish) || !(fish.level() instanceof ServerLevel level)) {
            return true;
        }
        int every = tier(fish).every;
        return every <= 2 || (fish.tickCount + fish.getId()) % every == 0;
    }

    /**
     * Whether the fish only coasts this tick instead of its whole tick: then it has moved on by its speed through open water (or
     * stayed where the water ends, for its next whole tick to sort out). Never out of the water, in a leap, on a hook, or for a
     * fish bigger than a block, whose box its corners do not cover.
     */
    public static boolean coasts(AbstractFish fish) {
        if (!on || !FishMind.has(fish) || !(fish.level() instanceof ServerLevel level) || !fish.isInWater() || fish.isPassenger()
                || fish.getBbWidth() > 1.0F || fish.getBbHeight() > 1.0F) {
            return false;
        }
        int whole = tier(fish).whole;
        if (whole <= 1 || (fish.tickCount + fish.getId()) % whole == 0) {
            return false;
        }
        Vec3 way = fish.getDeltaMovement();
        AABB box = fish.getBoundingBox().move(way);
        if (open(level, box)) {
            fish.setPos(fish.position().add(way));
        }
        return true;
    }

    /**
     * Whether a fish's box lies wholly in open water: every corner in water with nothing solid there (no waterlogged stairs, fences
     * or slabs). A box poking into a block would let the next whole tick sink the fish through it, as the game ignores a block a
     * box is already in.
     */
    private static boolean open(ServerLevel level, AABB box) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        double[] xs = {box.minX + EDGE, box.maxX - EDGE};
        double[] ys = {box.minY + EDGE, box.maxY - EDGE};
        double[] zs = {box.minZ + EDGE, box.maxZ - EDGE};
        for (double x : xs) {
            for (double y : ys) {
                for (double z : zs) {
                    pos.set(x, y, z);
                    BlockState state = level.getBlockState(pos);
                    if (!state.getFluidState().is(FluidTags.WATER) || !state.getCollisionShape(level, pos).isEmpty()) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    /** Whether the fish nudges the fish it touches this tick: never far off, now and then in sight. */
    public static boolean pushes(AbstractFish fish) {
        if (!on || !FishMind.has(fish) || !(fish.level() instanceof ServerLevel level)) {
            return true;
        }
        Tier tier = tier(fish);
        return tier == Tier.NEAR || tier == Tier.SEEN && (fish.tickCount + fish.getId()) % 4 == 0;
    }

    /**
     * Whether a player may see this fish do it: anything near or in sight; far off only a sign seen from afar ({@code sign}: a gulp,
     * a leap) and only while some player looks its way.
     */
    static boolean shows(AbstractFish fish, boolean sign) {
        if (!on) {
            return Budget.watched((ServerLevel) fish.level(), fish.position());
        }
        Tier tier = tier(fish);
        return tier != Tier.FAR || sign && FishMind.of(fish).sighted;
    }

    /**
     * How much likelier a chance taken at the fish's full ticks is, so a duller fish, asked less often, still does things as often:
     * a far school gulps as much as a near one.
     */
    static float pace(AbstractFish fish) {
        return on ? tier(fish).every / 2.0F : 1.0F;
    }

    /** Whether some player looks toward {@code at} within sight: no fish is put there for them to see appear. */
    static boolean inSight(ServerLevel level, Vec3 at) {
        return inSight(level, at, SIGHT);
    }

    /** As {@link #inSight(ServerLevel, Vec3)}, within {@code within} blocks of a player's eyes. */
    public static boolean inSight(ServerLevel level, Vec3 at, double within) {
        for (ServerPlayer player : level.players()) {
            if (!player.isRemoved() && sees(player, at, within)) {
                return true;
            }
        }
        return false;
    }

    public static Tier tier(AbstractFish fish) {
        FishMind mind = FishMind.of(fish);
        long now = fish.level().getGameTime();
        if (now >= mind.nextLook) {
            boolean first = mind.nextLook == 0L;
            mind.nextLook = now + LOOK_EVERY;
            look(fish, mind, first);
        }
        return mind.tier;
    }

    /** Looks round for players, floats and hooks; {@code first}: a fish new to the world takes its tier at once. */
    private static void look(AbstractFish fish, FishMind mind, boolean first) {
        Tier was = mind.tier;
        Tier is = Tier.FAR;
        boolean sighted = false;
        if (!FishMind.free(fish) || !(fish.level() instanceof ServerLevel level)) {
            is = Tier.NEAR;
        } else {
            double near = was == Tier.NEAR ? NEAR_OUT : NEAR_IN;
            double seen = was == Tier.FAR ? SEEN_IN : SEEN_OUT;
            Vec3 at = fish.position();
            for (ServerPlayer player : level.players()) {
                if (player.isRemoved()) {
                    continue;
                }
                TackleEntity tackle = AnglerLink.of(player);
                if (player.distanceToSqr(at) < near * near || tackle != null && tackle.distanceToSqr(at) < BAIT * BAIT) {
                    is = Tier.NEAR;
                    sighted = true;
                    break;
                }
                if (sees(player, at, SIGHT)) {
                    sighted = true;
                    if (player.distanceToSqr(at) < seen * seen) {
                        is = Tier.SEEN;
                    }
                }
            }
        }
        if (!first && is.ordinal() > was.ordinal() && ++mind.lower < HOLD) {
            is = was;
        } else {
            mind.lower = 0;
        }
        mind.tier = is;
        mind.sighted = sighted;
    }

    private static boolean sees(ServerPlayer player, Vec3 at, double within) {
        Vec3 to = at.subtract(player.getEyePosition());
        double distance = to.lengthSqr();
        if (distance >= within * within) {
            return false;
        }
        // The body's turn, not the head's: the same for a player, and set for one joined by a test.
        double along = to.dot(Vec3.directionFromRotation(player.getXRot(), player.getYRot()));
        return along > 0.0D && along * along > CONE * CONE * distance;
    }
}
