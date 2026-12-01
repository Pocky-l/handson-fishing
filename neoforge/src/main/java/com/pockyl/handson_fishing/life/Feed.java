package com.pockyl.handson_fishing.life;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.HandsOnFishing;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Food thrown into the water (bread, seeds, worms: the {@code fish_feed} tag): fish near it come up and nip at it until it is gone,
 * a crumb at a time. Water fed so stays good for a while: a float there gets its bite sooner, as with an angler's ground bait.
 */
public final class Feed {
    public static final TagKey<Item> FISH_FEED = TagKey.create(Registries.ITEM, HandsOnFishing.id("fish_feed"));

    /** How many fish nip at one piece at once. */
    static final int CROWD = 5;
    /** How far from where food was eaten, blocks, and how long after, ticks, a float's wait runs faster, and by how much. */
    static final double FED_REACH = 6.0D;
    static final long FED_TIME = 3600L;
    static final double FED_PACE = 1.4D;
    private static final int FED_MOST = 32;

    private static final Set<ItemEntity> FOOD = Collections.newSetFromMap(new WeakHashMap<>());
    private static final Map<ItemEntity, Integer> EATERS = new WeakHashMap<>();
    private static final List<Fed> FED = new ArrayList<>();

    private record Fed(ResourceKey<Level> level, Vec3 at, long until) {
    }

    private Feed() {
    }

    public static void onJoin(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide() && event.getEntity() instanceof ItemEntity item && item.getItem().is(FISH_FEED)) {
            FOOD.add(item);
        }
    }

    /** Whether any food lies anywhere: most of the time none, and no fish looks for it. */
    static boolean any() {
        return !FOOD.isEmpty();
    }

    /** The nearest food floating in the water within {@code reach} of {@code at} in {@code level} that has room for one more fish. */
    @Nullable
    static ItemEntity nearest(Level level, Vec3 at, double reach) {
        ItemEntity best = null;
        double bestDistance = reach * reach;
        for (Iterator<ItemEntity> it = FOOD.iterator(); it.hasNext(); ) {
            ItemEntity item = it.next();
            if (item.isRemoved() || !item.getItem().is(FISH_FEED)) {
                it.remove();
                continue;
            }
            if (item.level() != level || !item.isInWater() || EATERS.getOrDefault(item, 0) >= CROWD) {
                continue;
            }
            double distance = item.distanceToSqr(at);
            if (distance < bestDistance) {
                best = item;
                bestDistance = distance;
            }
        }
        return best;
    }

    static void join(ItemEntity item) {
        EATERS.merge(item, 1, Integer::sum);
    }

    static void leave(ItemEntity item) {
        EATERS.computeIfPresent(item, (any, count) -> count > 1 ? count - 1 : null);
    }

    /** A crumb of {@code item} eaten: one of the stack goes, the water there is fed. */
    static void eat(ItemEntity item) {
        item.getItem().shrink(1);
        if (item.getItem().isEmpty()) {
            item.discard();
        }
        Level level = item.level();
        long until = level.getGameTime() + FED_TIME;
        FED.removeIf(fed -> fed.until < level.getGameTime() || fed.level == level.dimension() && fed.at.distanceToSqr(item.position()) < 1.0D);
        if (FED.size() >= FED_MOST) {
            FED.remove(0);
        }
        FED.add(new Fed(level.dimension(), item.position(), until));
    }

    /** How much faster a float's wait runs at {@code at}: {@link #FED_PACE} where fish were fed lately, else 1. */
    public static double pace(Level level, Vec3 at) {
        return fed(level, at) ? FED_PACE : 1.0D;
    }

    /** Whether fish were fed within {@link #FED_REACH} of {@code at} lately. */
    public static boolean fed(Level level, Vec3 at) {
        long now = level.getGameTime();
        for (Fed fed : FED) {
            if (fed.until >= now && fed.level == level.dimension() && fed.at.distanceToSqr(at) <= FED_REACH * FED_REACH) {
                return true;
            }
        }
        return false;
    }

    /** Forgets every fed place (the tests). */
    public static void clear() {
        FED.clear();
    }
}
