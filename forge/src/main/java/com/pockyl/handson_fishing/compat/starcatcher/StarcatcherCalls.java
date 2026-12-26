package com.pockyl.handson_fishing.compat.starcatcher;

import com.wdiscute.starcatcher.bobentity.FishingBobEntity;
import com.wdiscute.starcatcher.data.FishCaughtCounter;
import com.wdiscute.starcatcher.fish.FishProperties;
import com.wdiscute.starcatcher.modifiers.catchmodifiers.AbstractCatchModifier;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/**
 * The few calls of Starcatcher's whose parameters changed between the versions we accept (5.x and 6.x), looked up as this version
 * has them. Everything else is called directly ({@link StarcatcherBridge}). A call neither version's shape fits throws
 * {@link NoSuchMethodError} when it is made, as a direct call would, and only then: the others still work.
 */
final class StarcatcherCalls {
    /** 6.x takes the server's player, 5.x any player. */
    private static final MethodHandle AWARD = first(
            () -> award(ServerPlayer.class),
            () -> award(Player.class));
    /** 6.x adds how many sweet spots of its minigame were hit: none on our rod. */
    private static final MethodHandle FISH_CAUGHT = first(
            () -> MethodHandles.insertArguments(fishCaught(int.class), 9, 0),
            () -> fishCaught());
    /** 5.x also asks whether its guide marks the entry as new. */
    private static final MethodHandle UPDATED = first(
            () -> updated(),
            () -> MethodHandles.insertArguments(updated(boolean.class), 5, false));

    private StarcatcherCalls() {
    }

    /** The catch in the angler's guide and statistics, with its toast. */
    static void award(FishProperties fp, @Nullable ResourceLocation key, ServerPlayer angler, int ticks, float percentile, boolean perfect,
            boolean golden) {
        try {
            found(AWARD, "awardFishCaughtCounter").invoke(fp, key, angler, ticks, percentile, perfect, golden, true);
        } catch (Throwable e) {
            throw unchecked(e);
        }
    }

    /** What a modifier of Starcatcher's does with a caught fish; there is no bob of its on our rod. */
    static void fishCaught(AbstractCatchModifier modifier, ServerPlayer angler, FishProperties fp, @Nullable ResourceLocation key, int ticks,
            float percentile, boolean perfect, boolean golden) {
        try {
            found(FISH_CAUGHT, "onFishCaught").invoke(modifier, (FishingBobEntity) null, angler, fp, key, ticks, percentile, perfect, golden);
        } catch (Throwable e) {
            throw unchecked(e);
        }
    }

    /** For the tests: the counter with one more catch. */
    static FishCaughtCounter updated(FishCaughtCounter counter, int ticks, float percentile) {
        try {
            return (FishCaughtCounter) found(UPDATED, "getUpdated").invoke(counter, ticks, percentile, false, false);
        } catch (Throwable e) {
            throw unchecked(e);
        }
    }

    private static MethodHandle award(Class<?> player) throws ReflectiveOperationException {
        return MethodHandles.publicLookup().findStatic(FishCaughtCounter.class, "awardFishCaughtCounter", MethodType.methodType(void.class,
                FishProperties.class, ResourceLocation.class, player, int.class, float.class, boolean.class, boolean.class, boolean.class));
    }

    private static MethodHandle fishCaught(Class<?>... more) throws ReflectiveOperationException {
        return MethodHandles.publicLookup().findVirtual(AbstractCatchModifier.class, "onFishCaught", MethodType.methodType(void.class,
                FishingBobEntity.class, ServerPlayer.class, FishProperties.class, ResourceLocation.class, int.class, float.class,
                boolean.class, boolean.class).appendParameterTypes(more));
    }

    private static MethodHandle updated(Class<?>... more) throws ReflectiveOperationException {
        return MethodHandles.publicLookup().findVirtual(FishCaughtCounter.class, "getUpdated", MethodType.methodType(FishCaughtCounter.class,
                int.class, float.class, boolean.class, boolean.class).appendParameterTypes(more));
    }

    /** The first shape this version has; null for none (the call says so when it is made). */
    @Nullable
    private static MethodHandle first(Shape... shapes) {
        for (Shape shape : shapes) {
            try {
                return shape.find();
            } catch (ReflectiveOperationException | LinkageError e) {
                // Not this version's.
            }
        }
        return null;
    }

    private static MethodHandle found(@Nullable MethodHandle handle, String name) {
        if (handle == null) {
            throw new NoSuchMethodError("Starcatcher's " + name + " has a shape we do not know");
        }
        return handle;
    }

    private static RuntimeException unchecked(Throwable e) {
        if (e instanceof Error error) {
            throw error;
        }
        return e instanceof RuntimeException exception ? exception : new IllegalStateException(e);
    }

    private interface Shape {
        MethodHandle find() throws ReflectiveOperationException;
    }
}
