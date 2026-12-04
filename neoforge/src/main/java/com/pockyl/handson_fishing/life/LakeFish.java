package com.pockyl.handson_fishing.life;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.compat.Starcatcher;
import com.pockyl.handson_fishing.tackle.LiveFish;

import java.util.Optional;

/**
 * Open water near a player is kept lively. The game spawns few fish (about twenty water animals for all the water round a player)
 * and none in a lake above sea level, where a float would bring fish out of nothing. Now and then, near a player, a quiet stretch
 * of open water gets one school or one loner of a kind its fishing would give there: the fish seen are the fish caught. Never
 * where a player looks, so no fish is seen appearing. Ordinary fish, they despawn as any do; {@link Attention} keeps the many of
 * them cheap.
 */
public final class LakeFish {
    /** Ticks between looks for each player. */
    private static final int EVERY = 80;
    /** How far from the player a look goes, blocks. */
    private static final int NEAR = 12;
    private static final int FAR = 24;
    /** Fewer fish than this within {@link #AROUND} blocks of the water is quiet: schools spread over the water. */
    private static final int QUIET = 4;
    private static final double AROUND = 12.0D;
    /** No more than this many fish within {@link Budget#RANGE} of a player come from here. */
    private static final int MOST_NEAR = 40;
    /** Open water: this many blocks every way at the top, this deep, this much sky. */
    private static final int OPEN = 2;
    private static final int DEEP = 3;
    private static final int SKY = 8;
    /** Tries of the fishing table for a fish that swims. */
    private static final int ROLLS = 8;

    private LakeFish() {
    }

    public static void tick(ServerLevel level) {
        if (!level.getGameRules().get(GameRules.SPAWN_MOBS)) {
            return;
        }
        long now = level.getGameTime();
        for (ServerPlayer player : level.players()) {
            if (!player.isSpectator() && player.isAlive() && (now + player.getId()) % EVERY == 0) {
                look(level, player);
            }
        }
    }

    private static void look(ServerLevel level, ServerPlayer player) {
        RandomSource random = level.getRandom();
        float angle = random.nextFloat() * Mth.TWO_PI;
        double distance = NEAR + random.nextDouble() * (FAR - NEAR);
        BlockPos top = top(level, BlockPos.containing(player.getX() + Mth.cos(angle) * distance, player.getY(),
                player.getZ() + Mth.sin(angle) * distance));
        if (top != null && !Attention.inSight(level, Vec3.atCenterOf(top))
                && level.getEntitiesOfClass(AbstractFish.class, player.getBoundingBox().inflate(Budget.RANGE)).size() < MOST_NEAR) {
            fill(level, top);
        }
    }

    /**
     * Gives the water whose top block is {@code top} a school or a loner, if it is open, deep and quiet enough and the fishing there
     * gives a fish that swims; true when it did.
     */
    public static boolean fill(ServerLevel level, BlockPos top) {
        if (!open(level, top)) {
            return false;
        }
        Vec3 middle = Vec3.atCenterOf(top);
        if (level.getEntitiesOfClass(AbstractFish.class, new AABB(middle, middle).inflate(AROUND, 10.0D, AROUND)).size() >= QUIET) {
            return false;
        }
        EntityType<?> kind = kind(level, top);
        return kind != null && spawn(level, kind, top, level.getRandom()) > 0;
    }

    /** The top block of water in the column at {@code pos}, from a little over the player down; null when there is none. */
    @Nullable
    private static BlockPos top(ServerLevel level, BlockPos pos) {
        BlockPos.MutableBlockPos at = pos.mutable().move(0, 8, 0);
        for (int i = 0; i < 24; i++) {
            if (level.getFluidState(at).is(FluidTags.WATER)) {
                return Swim.open(level, at.above()) ? at.immutable() : null;
            }
            at.move(0, -1, 0);
        }
        return null;
    }

    /** Still, open water with sky over it: every block round the top water too, deep enough, no roof. */
    private static boolean open(ServerLevel level, BlockPos top) {
        if (level.getBrightness(LightLayer.SKY, top.above()) < SKY) {
            return false;
        }
        for (int dx = -OPEN; dx <= OPEN; dx++) {
            for (int dz = -OPEN; dz <= OPEN; dz++) {
                BlockPos at = top.offset(dx, 0, dz);
                if (!level.getFluidState(at).is(FluidTags.WATER) || !Swim.open(level, at.above())) {
                    return false;
                }
            }
        }
        for (int down = 1; down < DEEP; down++) {
            if (!level.getFluidState(top.below(down)).is(FluidTags.WATER)) {
                return false;
            }
        }
        return true;
    }

    /** A kind that lives here: the fishing table rolled at this water until it gives a fish that swims. */
    @Nullable
    private static EntityType<?> kind(ServerLevel level, BlockPos top) {
        LootParams params = new LootParams.Builder(level)
                .withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(top))
                .withParameter(LootContextParams.TOOL, ItemStack.EMPTY)
                .create(LootContextParamSets.FISHING);
        LootTable table = level.getServer().reloadableRegistries().getLootTable(BuiltInLootTables.FISHING);
        for (int i = 0; i < ROLLS; i++) {
            for (ItemStack stack : table.getRandomItems(params)) {
                Optional<EntityType<?>> type = LiveFish.typeOf(stack.getItem());
                // Never Starcatcher's stand-in: made by its type alone it would wear no fish and pick one of its own.
                if (type.isPresent() && type.get().builtInRegistryHolder().is(FishMind.LIVELY) && Starcatcher.standIn(stack.getItem()).isEmpty()) {
                    return type.get();
                }
            }
        }
        return null;
    }

    private static int spawn(ServerLevel level, EntityType<?> kind, BlockPos top, RandomSource random) {
        int count = kind.builtInRegistryHolder().is(FishMind.SCHOOLS) ? 3 + random.nextInt(3) : 1;
        int made = 0;
        double depth = 1.5D + random.nextDouble() * (DEEP - 2.0D);
        for (int i = 0; i < count; i++) {
            Vec3 at = new Vec3(top.getX() + 0.5D + (random.nextDouble() - 0.5D) * 2.0D, top.getY() + 0.9D - depth,
                    top.getZ() + 0.5D + (random.nextDouble() - 0.5D) * 2.0D);
            if (!Swim.water(level, at) || !Swim.water(level, at.add(0.0D, 0.4D, 0.0D))) {
                continue;
            }
            Entity fish = kind.spawn(level, BlockPos.containing(at), EntitySpawnReason.NATURAL);
            if (fish == null) {
                break;
            }
            fish.snapTo(at.x, at.y, at.z, random.nextFloat() * 360.0F, 0.0F);
            made++;
        }
        return made;
    }
}
