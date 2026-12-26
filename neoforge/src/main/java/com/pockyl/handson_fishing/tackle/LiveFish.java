package com.pockyl.handson_fishing.tackle;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.MobDespawnEvent;
import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.angler.FishTraits;
import com.pockyl.handson_fishing.compat.Starcatcher;
import com.pockyl.handson_fishing.life.Attention;
import com.pockyl.handson_fishing.port.Clamp;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

/**
 * A real fish of the world on its way to the hook, at it, or on it. A fish of the lake nearby is taken first; when there is none,
 * one of the kind that would be caught comes from further off in the water, out of sight. While the bobber leads it the fish's
 * own mind is off ({@code NoAI}: no fleeing from the angler, no schooling) and the bobber swims it; let go, it is a fish of the
 * lake again. A fish is matched to its catch by name: the item and the entity share their id (vanilla's cod, salmon, pufferfish
 * and tropical fish, every fish of Aquaculture).
 */
public final class LiveFish {
    /** Marks a fish the bobber leads, so one left without its mind (a world saved mid-fight) gets it back on load. */
    private static final String HELD = "handson_fishing_held";
    /** Marks a fish an angler let go: killed, it drops nothing; caught again, it pays no experience. */
    private static final String LET_GO = "handson_fishing_let_go";
    /** Marks a fish that swam in for a bait (none of the lake was near): it leaves with the line unless it is hooked. */
    private static final String SUMMONED = "handson_fishing_summoned";
    /** How far a fish of the lake notices a bait: blocks around the hook, and up or down. */
    private static final double NOTICE = 12.0D;
    private static final double NOTICE_HEIGHT = 5.0D;
    /** How far a free predator notices a moving spoon, and how far behind and under it one comes up when none is that near. */
    public static final double DASH_NOTICE = 6.0D;
    private static final double DASH_NEAR = 2.0D;
    private static final double DASH_FAR = 3.5D;
    /** Where a player would see one come up there, a predator comes from up to this far off, out of their sight, and dashes. */
    private static final double DASH_HIDDEN = 12.0D;
    /** How far from the hook a newcomer shows up: as far as the water allows, from the furthest down to the nearest. */
    private static final double ARRIVE_FAR = 16.0D;
    private static final double ARRIVE_NEAR = 4.0D;
    /**
     * A newcomer never shows up where a player sees it, so no fish comes out of nowhere by the bank: out of every player's
     * sight, or further than this from their eyes and at least {@link #HIDDEN_DEEP} under the water.
     */
    private static final double HIDDEN_FAR = 14.0D;
    private static final double HIDDEN_DEEP = 1.0D;
    /** Degrees a fish turns a tick at most: it curves, never snaps round. */
    private static final float TURN = 14.0F;
    /** What many mods put before a fish's name for its item. */
    private static final String RAW = "raw_";
    /** Whether each kind's entity is a fish that can be led to the hook, found once per type (making one is not free). */
    private static final Map<EntityType<?>, Boolean> LEADABLE = new ConcurrentHashMap<>();

    private final AbstractFish fish;
    private final ItemStack item;

    private LiveFish(AbstractFish fish, ItemStack item) {
        this.fish = fish;
        this.item = item;
    }

    /** The fish's catch: its own kind, one of it. */
    public ItemStack item() {
        return item.copy();
    }

    public AbstractFish entity() {
        return fish;
    }

    public int id() {
        return fish.getId();
    }

    public Vec3 position() {
        return fish.position();
    }

    public boolean alive() {
        return fish.isAlive() && !fish.isRemoved();
    }

    // ---- Who comes ----

    /** The item a fish lands as: the item named as its entity (or the one Starcatcher's stand-in wears), or the raw fish of that name, or empty when there is none. */
    public static ItemStack itemOf(Entity fish) {
        ItemStack worn = Starcatcher.wornFish(fish);
        if (!worn.isEmpty()) {
            return worn;
        }
        Identifier id = BuiltInRegistries.ENTITY_TYPE.getKey(fish.getType());
        Item item = BuiltInRegistries.ITEM.getValue(id);
        if (item != Items.AIR) {
            return new ItemStack(item);
        }
        ItemStack raw = new ItemStack(BuiltInRegistries.ITEM.getValue(id.withPrefix(RAW)));
        return FishTraits.isFish(raw) ? raw : ItemStack.EMPTY;
    }

    /** The entity a fish item swims as, if there is one by its name; Starcatcher's fish swim as its stand-in. */
    public static Optional<EntityType<?>> typeOf(Item item) {
        Optional<EntityType<?>> own = ownType(item);
        return own.isPresent() ? own : Starcatcher.standIn(item);
    }

    /**
     * The creature of a fish item's own kind, no stand-in: the one of the item's name, or of its name without "raw_" (Unusual Fish's
     * raw picklefish is its picklefish).
     */
    public static Optional<EntityType<?>> ownType(Item item) {
        Identifier id = BuiltInRegistries.ITEM.getKey(item);
        Optional<EntityType<?>> own = BuiltInRegistries.ENTITY_TYPE.getOptional(id);
        return own.isPresent() || !id.getPath().startsWith(RAW) ? own
                : BuiltInRegistries.ENTITY_TYPE.getOptional(id.withPath(id.getPath().substring(RAW.length())));
    }

    /**
     * Whether a fish of {@code item}'s kind can swim to the hook where the angler sees it: its entity is a fish this mod leads.
     * Other mods' fish that are creatures of their own rather than fish, and kinds with no entity, bite unseen.
     */
    public static boolean swims(ServerLevel level, Item item) {
        return typeOf(item).map(type -> LEADABLE.computeIfAbsent(type, kind -> {
            Entity made = kind.create(level, net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);
            if (made != null) {
                made.discard();
            }
            return made instanceof AbstractFish;
        })).orElse(false);
    }

    /**
     * The nearest fish of the lake of {@code kind} that can reach the hook by water: free (not led by another bobber, not a pet
     * let out of a bucket), in the water. Only the rolled kind: the lake's other fish never take the place of the catch.
     */
    @Nullable
    public static LiveFish seek(ServerLevel level, Vec3 hook, Item kind) {
        return seek(level, hook, kind, NOTICE);
    }

    /** As {@link #seek(ServerLevel, Vec3, Item)}, within {@code reach} blocks around the hook. */
    @Nullable
    public static LiveFish seek(ServerLevel level, Vec3 hook, Item kind, double reach) {
        return seek(level, hook, reach, item -> item == kind);
    }

    /** The nearest fish of any kind that lands as an item {@code takes} near the hook (within {@link #NOTICE}), as {@link #seek}. */
    @Nullable
    public static LiveFish seekAny(ServerLevel level, Vec3 hook, Predicate<Item> takes) {
        return seek(level, hook, NOTICE, takes);
    }

    /** As {@link #seekAny(ServerLevel, Vec3, Predicate)}, within {@code reach} blocks around the hook. */
    @Nullable
    public static LiveFish seekAny(ServerLevel level, Vec3 hook, double reach, Predicate<Item> takes) {
        return seek(level, hook, reach, takes);
    }

    @Nullable
    private static LiveFish seek(ServerLevel level, Vec3 hook, double reach, Predicate<Item> takes) {
        AABB around = new AABB(hook, hook).inflate(reach, Math.min(reach, NOTICE_HEIGHT), reach);
        List<AbstractFish> near = level.getEntitiesOfClass(AbstractFish.class, around, fish -> fish.isAlive() && !fish.isNoAi()
                && !fish.fromBucket() && fish.isInWater() && !held(fish) && !itemOf(fish).isEmpty() && takes.test(itemOf(fish).getItem()));
        near.sort(Comparator.comparingDouble(fish -> fish.distanceToSqr(hook)));
        for (AbstractFish fish : near) {
            if (waterBetween(level, fish.position().add(0.0D, fish.getBbHeight() * 0.5D, 0.0D), hook)) {
                return lead(fish, itemOf(fish));
            }
        }
        return null;
    }

    /**
     * A fish of {@code catchItem}'s kind arriving from out in the water: as far from the hook as the water lets it (away from
     * the angler's side where it can), at the hook's depth or a little deeper, with open water all the way, where no player sees
     * it appear ({@link #hidden}). Null when the kind has no fish to swim or there is no such place for it: it bites unseen.
     */
    @Nullable
    public static LiveFish arrive(ServerLevel level, Vec3 hook, Vec3 angler, Item catchItem, RandomSource random) {
        Optional<EntityType<?>> type = typeOf(catchItem);
        if (type.isEmpty() || !swims(level, catchItem)) {
            return null;
        }
        float away = (float) Mth.atan2(hook.z - angler.z, hook.x - angler.x);
        for (int i = 0; i < 48; i++) {
            double distance = Mth.lerp(i % 24 / 23.0D, ARRIVE_FAR, ARRIVE_NEAR);
            // Away from the angler first; then from any side, along the bank too, wherever they do not look.
            float angle = away + (float) random.triangle(0.0D, Mth.PI * (i < 24 ? 0.6D : 1.0D));
            Vec3 at = new Vec3(hook.x + Mth.cos(angle) * distance, hook.y - random.nextDouble() * 0.8D, hook.z + Mth.sin(angle) * distance);
            if (!water(level, at) || !water(level, at.add(0.0D, 0.4D, 0.0D)) || !hidden(level, at)
                    || !waterBetween(level, at, hook)) {
                continue;
            }
            LiveFish fish = spawn(level, type.get(), at, angle, catchItem);
            if (fish != null) {
                return fish;
            }
        }
        return null;
    }

    /** Whether the water round the hook is too small for a fish to come from anywhere: none {@link #ARRIVE_NEAR} blocks off, any way. */
    public static boolean cramped(Level level, Vec3 hook) {
        for (int i = 0; i < 16; i++) {
            float angle = Mth.TWO_PI * i / 16.0F;
            Vec3 at = hook.add(Mth.cos(angle) * ARRIVE_NEAR, 0.0D, Mth.sin(angle) * ARRIVE_NEAR);
            if (water(level, at) && waterBetween(level, at, hook)) {
                return false;
            }
        }
        return true;
    }

    /**
     * A predator of {@code catchItem}'s kind coming up at a spoon: behind and under it, away from the angler, {@link #DASH_NEAR} to
     * {@link #DASH_FAR} blocks off, facing it, with water all the way; where a player would see it appear, from further off out of
     * their sight ({@link #hidden}), up to {@link #DASH_HIDDEN}. Null when the kind has no fish to swim or there is no room.
     */
    @Nullable
    public static LiveFish below(ServerLevel level, Vec3 spoon, Vec3 angler, Item catchItem, RandomSource random) {
        Optional<EntityType<?>> type = typeOf(catchItem);
        if (type.isEmpty() || !swims(level, catchItem)) {
            return null;
        }
        float away = (float) Mth.atan2(spoon.z - angler.z, spoon.x - angler.x);
        for (int i = 0; i < 48; i++) {
            // Close behind the spoon first, then further off; with a bank there, from the side or ahead of it.
            double distance = Mth.lerp(random.nextDouble(), DASH_NEAR, i < 24 ? DASH_FAR : DASH_HIDDEN);
            float angle = away + (float) random.triangle(0.0D, Mth.PI * (i % 24 < 12 ? 0.4D : 1.0D));
            Vec3 at = new Vec3(spoon.x + Mth.cos(angle) * distance, spoon.y - 0.4D - random.nextDouble() * 0.8D,
                    spoon.z + Mth.sin(angle) * distance);
            for (int up = 0; up < 3 && !water(level, at); up++) {
                // The bottom is near: it comes from a little higher.
                at = at.add(0.0D, 0.4D, 0.0D);
            }
            if (!water(level, at) || !water(level, at.add(0.0D, 0.4D, 0.0D)) || !hidden(level, at)
                    || !waterBetween(level, at, spoon)) {
                continue;
            }
            LiveFish fish = spawn(level, type.get(), at, angle, catchItem);
            if (fish != null) {
                return fish;
            }
        }
        return null;
    }

    /** Whether a fish put at {@code at} is not seen appearing: out of every player's sight, or far from their eyes and down in the water. */
    static boolean hidden(ServerLevel level, Vec3 at) {
        if (Attention.inSight(level, at, HIDDEN_FAR)) {
            return false;
        }
        double surface = WaterSurface.at(level, at);
        return Double.isNaN(surface) || surface - at.y >= HIDDEN_DEEP || !Attention.inSight(level, at, ARRIVE_FAR * 4.0D);
    }

    /** A fish of {@code catchItem}'s kind right at the hook: for a bite that cannot wait for a fish to swim in (the tests). */
    @Nullable
    public static LiveFish atHook(ServerLevel level, Vec3 hook, Item catchItem) {
        return typeOf(catchItem).map(type -> spawn(level, type, hook.subtract(0.0D, 0.15D, 0.0D), 0.0F, catchItem)).orElse(null);
    }

    @Nullable
    private static LiveFish spawn(ServerLevel level, EntityType<?> type, Vec3 at, float angle, Item catchItem) {
        Entity created = type.create(level, net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);
        if (!(created instanceof AbstractFish fish)) {
            if (created != null) {
                created.discard();
            }
            return null;
        }
        // A stand-in of Starcatcher's wears the kind that comes.
        Starcatcher.dress(fish, catchItem);
        // Facing the hook: it swims in.
        fish.snapTo(at.x, at.y, at.z, angle * Mth.RAD_TO_DEG + 90.0F, 0.0F);
        EventHooks.finalizeMobSpawn(fish, level, level.getCurrentDifficultyAt(fish.blockPosition()), EntitySpawnReason.NATURAL, null);
        if (!level.addFreshEntity(fish)) {
            return null;
        }
        // Marked once in the world: a fish loaded with the mark (saved before it was hooked or gone) never joins.
        fish.getPersistentData().putBoolean(SUMMONED, true);
        return lead(fish, new ItemStack(catchItem));
    }

    /** Whether this fish swam in for a bait and was not hooked: it is never a free fish of the lake. */
    public static boolean summoned(Entity fish) {
        return fish.getPersistentData().getBooleanOr(SUMMONED, false);
    }

    /** Hooked: from here the fish is the angler's catch, or a fish of the lake should it ever get free. */
    public void hooked() {
        fish.getPersistentData().remove(SUMMONED);
    }

    private static LiveFish lead(AbstractFish fish, ItemStack item) {
        fish.setNoAi(true);
        fish.getPersistentData().putBoolean(HELD, true);
        fish.getNavigation().stop();
        return new LiveFish(fish, item);
    }

    /** Whether a tackle leads this fish: coming to the bait, at it, or on the hook. */
    public static boolean held(Entity fish) {
        return fish.getPersistentData().getBooleanOr(HELD, false);
    }

    /** Marks a fish swimming off as one an angler let go. */
    public static void markLetGo(Entity fish) {
        fish.getPersistentData().putBoolean(LET_GO, true);
    }

    /** Whether an angler let this fish go before. */
    public static boolean letGoBefore(Entity fish) {
        return fish.getPersistentData().getBooleanOr(LET_GO, false);
    }

    /**
     * A fish saved while led gets its own mind back as it comes into the world; one that swam in for a bait and was saved before it
     * was hooked or gone is gone.
     */
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof AbstractFish fish)) {
            return;
        }
        if (summoned(fish)) {
            event.setCanceled(true);
            return;
        }
        if (held(fish)) {
            fish.getPersistentData().remove(HELD);
            fish.setNoAi(false);
        }
    }

    /** A led fish stays in the world while the bobber leads it, however far the nearest player is. */
    public static void onDespawn(MobDespawnEvent event) {
        if (held(event.getEntity())) {
            event.setResult(MobDespawnEvent.Result.DENY);
        }
    }

    /** Whether every point along the way is water: a fish never comes over land or from another pond. */
    public static boolean waterBetween(Level level, Vec3 from, Vec3 to) {
        double length = from.distanceTo(to);
        int steps = Math.max(1, Mth.ceil(length / 0.5D));
        for (int i = 0; i <= steps; i++) {
            if (!water(level, from.lerp(to, (double) i / steps))) {
                return false;
            }
        }
        return true;
    }

    public static boolean water(Level level, Vec3 at) {
        return level.getFluidState(BlockPos.containing(at)).is(FluidTags.WATER);
    }

    // ---- How it swims ----

    /**
     * Swims the fish so its mouth goes toward {@code mouth}, at most {@code speed} blocks a tick, turning as a fish turns. It faces
     * {@code faceTo} when given (hovering at the bait), else the way it swims.
     */
    public void swimTo(Vec3 mouth, @Nullable Vec3 faceTo, double speed) {
        Vec3 body = fish.position();
        float yaw = fish.getYRot();
        Vec3 want = mouth.subtract(mouthOffset(yaw));
        Vec3 delta = want.subtract(body);
        Vec3 look = faceTo != null ? faceTo.subtract(mouth(fish, 1.0F)) : delta;
        if (look.horizontalDistanceSqr() > 1.0E-4D) {
            yaw = turn(yaw, yawOf(look));
        }
        double distance = delta.length();
        Vec3 step = distance < 1.0E-4D ? Vec3.ZERO : delta.scale(Math.min(speed, distance) / distance);
        move(step, yaw);
    }

    /**
     * Swims the fish by {@code step} while it faces the way ({@code x}, {@code z}) it wants to go, turning toward it at most
     * {@code rate} degrees a tick: a hooked fish pulls one way and is drawn the other, and turns slowly, as a fish on a line does.
     */
    public void swimFacing(Vec3 step, float x, float z, float rate) {
        float yaw = fish.getYRot();
        float want = yawOf(new Vec3(x, 0.0D, z));
        yaw += Clamp.clamp(Mth.wrapDegrees(want - yaw), -rate, rate);
        move(step, yaw);
    }

    /** Moves the fish by {@code step} without turning it: the line holding it back. */
    public void shift(Vec3 step) {
        move(step, fish.getYRot());
    }

    /** Swims the fish by {@code step}, facing the way it goes. */
    void swimAlong(Vec3 step) {
        move(step, step.horizontalDistanceSqr() > 1.0E-6D ? yawOf(step) : fish.getYRot());
    }

    private void move(Vec3 step, float yaw) {
        Vec3 before = fish.position();
        // Moved as an entity moves: never through the bottom or the bank.
        fish.move(MoverType.SELF, step);
        if (!water(fish.level(), fish.position().add(0.0D, fish.getBbHeight() * 0.5D, 0.0D))) {
            // A fish does not swim out onto land: back where it was.
            fish.setPos(before.x, before.y, before.z);
        }
        fish.setDeltaMovement(step);
        fish.setYRot(yaw);
        fish.setYBodyRot(yaw);
        fish.setYHeadRot(yaw);
        fish.setXRot((float) (-Mth.atan2(step.y, Math.max(0.01D, step.horizontalDistance())) * Mth.RAD_TO_DEG * 0.5D));
        // Sent every tick, as the float is: the line between them stays tight.
        fish.needsSync = true;
    }

    /**
     * Lets the fish go: a fish of the lake gets its own mind back and darts away from {@code from}; one that swam in for the bait
     * swims off away from {@code angler} and is gone ({@link LeavingFish}), still drawn at {@code scale}.
     */
    public void release(Vec3 from, double speed, @Nullable Player angler, float scale) {
        if (!alive()) {
            return;
        }
        if (summoned(fish)) {
            LeavingFish.start(this, angler, from, scale);
            return;
        }
        fish.getPersistentData().remove(HELD);
        fish.setNoAi(false);
        Vec3 away = fish.position().subtract(from).multiply(1.0D, 0.0D, 1.0D);
        away = away.lengthSqr() < 1.0E-4D ? new Vec3(1.0D, 0.0D, 0.0D) : away.normalize();
        fish.setDeltaMovement(away.scale(speed).add(0.0D, -0.05D, 0.0D));
        fish.setYRot(yawOf(away));
        fish.setYBodyRot(fish.getYRot());
        fish.needsSync = true;
    }

    /** The fish leaves the water on the line: from here the catch on the hook is drawn instead. */
    public void lift() {
        fish.getPersistentData().remove(HELD);
        fish.discard();
    }

    // ---- Where its mouth is (both sides) ----

    /** The fish's mouth: the front of its body, halfway up. */
    public static Vec3 mouth(Entity fish, float partialTick) {
        float yaw = fish instanceof AbstractFish living ? Mth.rotLerp(partialTick, living.yBodyRotO, living.yBodyRot)
                : fish.getViewYRot(partialTick);
        return fish.getPosition(partialTick).add(offset(fish, yaw));
    }

    private Vec3 mouthOffset(float yaw) {
        return offset(fish, yaw);
    }

    private static Vec3 offset(Entity fish, float yaw) {
        double reach = fish.getBbWidth() * 0.5D + 0.05D;
        float rad = yaw * Mth.DEG_TO_RAD;
        return new Vec3(-Mth.sin(rad) * reach, fish.getBbHeight() * 0.5D, Mth.cos(rad) * reach);
    }

    private static float yawOf(Vec3 way) {
        return (float) (Mth.atan2(-way.x, way.z) * Mth.RAD_TO_DEG);
    }

    private static float turn(float from, float to) {
        return from + Clamp.clamp(Mth.wrapDegrees(to - from), -TURN, TURN);
    }
}
