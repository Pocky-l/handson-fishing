package com.pockyl.handson_fishing.compat;

import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.component.ItemContainerContents;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.angler.FishTraits;
import com.pockyl.handson_fishing.compat.aquaculture.AquaBridge;
import com.pockyl.handson_fishing.rod.HookKind;

/**
 * Aquaculture 2, optional: every question the mod asks of it, answered by {@link AquaBridge} when it is installed and
 * with "none" when it is not. Nothing else outside {@code compat/aquaculture} (and the two mixins into its classes, applied
 * only with it) touches its classes.
 */
public final class Aquaculture {
    public static final String MOD_ID = "aquaculture";

    private Aquaculture() {
    }

    public static boolean loaded() {
        return Loaded.VALUE;
    }

    public static void register(IEventBus modBus) {
        if (loaded()) {
            AquaBridge.register(modBus);
        }
    }

    /** Aquaculture's hook a stack is, null when it is none (or Aquaculture is not installed). */
    @Nullable
    public static HookKind hook(ItemStack stack) {
        return loaded() ? AquaBridge.hook(stack) : null;
    }

    /** Whether a hook of Aquaculture (or of one of its addons, Lava Fishing's) fishes lava: its fluids hold lava. */
    public static boolean lavaHook(ItemStack stack) {
        return loaded() && AquaBridge.lavaHook(stack);
    }

    public static boolean isBait(ItemStack stack) {
        return loaded() && AquaBridge.isBait(stack);
    }

    public static int baitLure(ItemStack bait) {
        return loaded() ? AquaBridge.baitLure(bait) : 0;
    }

    /** The sound of a bait worn through, null to play none of Aquaculture's. */
    @Nullable
    public static SoundEvent baitBreakSound() {
        return loaded() ? AquaBridge.baitBreakSound() : null;
    }

    /** Aquaculture's weights for a kind of fish, null when it has none. */
    @Nullable
    public static FishTraits.Weights weights(Item kind) {
        return loaded() ? AquaBridge.weights(kind) : null;
    }

    /** The fillets Aquaculture's recipe gives for one fish of this kind; 0 without Aquaculture or for a kind it does not cut. */
    public static int fillets(Item kind) {
        return loaded() ? AquaBridge.fillets(kind) : 0;
    }

    /** Whether Aquaculture gives fish a random weight when they are fished (its setting {@code randomWeight}). */
    public static boolean randomWeight() {
        return loaded() && AquaBridge.randomWeight();
    }

    /** Aquaculture's fish fillet, empty without it. */
    public static ItemStack fillet(int count) {
        return loaded() ? AquaBridge.fillet(count) : ItemStack.EMPTY;
    }

    /** Aquaculture's fish bones, empty without it. */
    public static ItemStack fishBones(int count) {
        return loaded() ? AquaBridge.fishBones(count) : ItemStack.EMPTY;
    }

    /** A fillet knife: -1 when the stack is none, 0 a plain one, 1 a neptunium one. */
    public static int knife(ItemStack stack) {
        return loaded() ? AquaBridge.knife(stack) : -1;
    }

    /** Neptunium's tool tier for a neptunium blank; null without Aquaculture (no neptunium to install then). */
    @Nullable
    public static Tier neptunium() {
        return loaded() ? AquaBridge.neptunium() : null;
    }

    /** Whether Aquaculture is in and its neptunium is on (its config); the neptunium blank and reel need both. */
    public static boolean neptuniumEnabled() {
        return loaded() && AquaBridge.neptuniumEnabled();
    }

    /** Whether a fish's goal is Aquaculture's schooling, replaced by ours. */
    public static boolean isSchoolGoal(Goal goal) {
        return loaded() && AquaBridge.isSchoolGoal(goal);
    }

    /** The fish shown on Aquaculture's fish mount, null when the entity is none. */
    @Nullable
    public static ItemStack mountedFish(Entity entity) {
        return loaded() ? AquaBridge.mountedFish(entity) : null;
    }

    /** Aquaculture's creative tab, null without it. */
    @Nullable
    public static ResourceKey<CreativeModeTab> tab() {
        return loaded() ? AquaBridge.tab() : null;
    }

    /** Read once, the first time it is asked: the mod list is complete by then. */
    private static final class Loaded {
        static final boolean VALUE = ModList.get().isLoaded(MOD_ID);
    }

    /** An item's colour before it is dyed when it is Aquaculture's line or bobber, -1 otherwise. */
    public static int tackleColor(Item item) {
        return loaded() ? AquaBridge.tackleColor(item) : -1;
    }

    /** Client: Aquaculture's line drawn in its undyed colour (registered after its own handler, so ours wins). */
    public static void registerItemColors(RegisterColorHandlersEvent.Item event) {
        if (loaded()) {
            AquaBridge.registerItemColors(event);
        }
    }

    /** 1.21.1: the tackle Aquaculture kept on a rod built while the mod was its addon, null when there is none. */
    @Nullable
    public static ItemContainerContents oldTackle(ItemStack rod) {
        return loaded() ? AquaBridge.oldTackle(rod) : null;
    }

    /** Forgets the tackle Aquaculture kept on a rod, once ours holds it. */
    public static void dropOldTackle(ItemStack rod) {
        if (loaded()) {
            AquaBridge.dropOldTackle(rod);
        }
    }

    /** A fish's weight in Aquaculture's component, below 0 without one. */
    public static double fishWeight(ItemStack fish) {
        return loaded() ? AquaBridge.fishWeight(fish) : -1.0D;
    }

    /** Aquaculture's own random weight (its config's {@code randomWeight}) with its size word. */
    public static void setRandomWeight(ItemStack fish, float weight, double max) {
        if (loaded()) {
            AquaBridge.setRandomWeight(fish, weight, max);
        }
    }

    /** Writes a fish's weight in Aquaculture's component too (its tooltip, fillets and mounts read it), and drops its size word. */
    public static void setFishWeight(ItemStack fish, float weight) {
        if (loaded()) {
            AquaBridge.setFishWeight(fish, weight);
        }
    }
}
