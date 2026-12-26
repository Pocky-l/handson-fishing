package com.pockyl.handson_fishing.compat;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.neoforged.fml.ModList;
import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.compat.stardew.StardewBridge;
import com.pockyl.handson_fishing.compat.stardew.StardewTackle;
import com.pockyl.handson_fishing.rod.RodData;
import com.pockyl.handson_fishing.rod.RodTackle;
import com.pockyl.handson_fishing.rod.TackleStats;
import com.pockyl.handson_fishing.rod.TackleTable;
import com.pockyl.handson_fishing.tackle.CatchRoll;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Stardew Fishing, optional: its bobbers go on our float slot ({@link StardewTackle}), a good fish landed on our rod brings up one
 * of its treasure chests now and then, and its legendary fish keep the note of who caught them. Its minigame never starts on our
 * rod: the chest is rolled at the landing by its own chances. Its settings and the note are read through {@link StardewBridge}
 * behind {@link #guard}; its loot tables, attributes and sounds are known by id.
 */
public final class StardewFishing {
    public static final String MOD_ID = "stardew_fishing";
    /** The fewest stars of a fish that brings a chest: its loot is rich, and a small fish is no work to land. */
    public static final int CHEST_STARS = 2;
    /** What a point of the rod's luck adds to the chest's chance, and what the treasure bobber does: Stardew Fishing's own numbers. */
    private static final double LUCK_BONUS = 0.021D;
    private static final double BOBBER_BONUS = 0.05D;
    /** A golden chest is rolled twice, one in four a third time, and half of those a fourth. */
    private static final int GOLDEN_ROLLS = 2;
    private static final float THIRD_ROLL = 0.25F;
    private static final float FOURTH_ROLL = 0.5F;

    private static final ResourceLocation TREASURE_BONUS = id("treasure_chance_bonus");
    private static final ResourceLocation GOLDEN_BONUS = id("golden_chest_bonus");

    private static volatile boolean broken;

    private StardewFishing() {
    }

    /** What came up in a chest; {@link #NONE} for no chest. */
    public record Chest(List<ItemStack> loot, boolean golden) {
        public static final Chest NONE = new Chest(List.of(), false);

        public boolean isEmpty() {
            return loot.isEmpty();
        }
    }

    public static boolean loaded() {
        return Loaded.VALUE && !broken;
    }

    /** What its bobber gives on our float slot, null for any other item. */
    @Nullable
    public static TackleTable.Part bobberPart(Item bobber) {
        return loaded() ? StardewTackle.bobber(bobber) : null;
    }

    /** The painted colour of its bobber on our float: its dye, or a colour of its own; {@code otherwise} for any other stack. */
    public static int floatColor(ItemStack bobber, int otherwise) {
        return loaded() ? StardewTackle.floatColor(bobber, otherwise) : otherwise;
    }

    /** A legendary fish of its landed by {@code angler} gets its note of who caught it and when; any other stack stays as it is. */
    public static void landed(Player angler, ItemStack fish) {
        if (loaded()) {
            guard(() -> {
                StardewBridge.recordLegendary(angler, fish);
                return null;
            }, null);
        }
    }

    /**
     * The chest that comes up with a fish of {@code stars} landed with {@code rod} in {@code level}: none without Stardew Fishing, with
     * a fish under {@link #CHEST_STARS} stars (junk has none), or when the roll says no.
     */
    public static Chest chest(ServerLevel level, Player angler, ItemStack rod, int stars, RandomSource random) {
        if (!loaded() || stars < CHEST_STARS || random.nextDouble() >= chestChance(angler, rod)) {
            return Chest.NONE;
        }
        boolean golden = random.nextDouble() < goldenChance(angler);
        return new Chest(loot(level, golden, random), golden);
    }

    /** The chance of a chest with a good fish: its setting, the angler's attribute, the rod's luck and the treasure bobber. */
    public static double chestChance(LivingEntity angler, ItemStack rod) {
        if (!loaded()) {
            return 0.0D;
        }
        double chance = guard(StardewBridge::chestChance, 0.0D) + attribute(angler, TREASURE_BONUS)
                + (CatchRoll.luck(rod, angler instanceof Player player ? player : null) + TackleStats.of(rod).luck()) * LUCK_BONUS;
        // A spoon takes the float's place.
        boolean floats = !RodData.hasLure(rod);
        return floats && StardewTackle.drawsChests(RodTackle.slots(rod).getStackInSlot(RodTackle.BOBBER).getItem()) ? chance + BOBBER_BONUS : chance;
    }

    /** The chance that a chest is a golden one: its setting and the angler's attribute. */
    public static double goldenChance(LivingEntity angler) {
        return loaded() ? guard(StardewBridge::goldenChance, 0.0D) + attribute(angler, GOLDEN_BONUS) : 0.0D;
    }

    /** What a chest holds: its loot table for the dimension, rolled as Stardew Fishing rolls it. */
    public static List<ItemStack> loot(ServerLevel level, boolean golden, RandomSource random) {
        int rolls = 1;
        if (golden) {
            rolls = GOLDEN_ROLLS;
            if (random.nextFloat() < THIRD_ROLL) {
                rolls++;
                if (random.nextFloat() < FOURTH_ROLL) {
                    rolls++;
                }
            }
        }
        LootTable table = level.getServer().reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE,
                id(level.dimension() == Level.NETHER ? "treasure_chest_nether" : "treasure_chest")));
        List<ItemStack> items = new ArrayList<>();
        for (int i = 0; i < rolls; i++) {
            items.addAll(table.getRandomItems(new LootParams.Builder(level).create(LootContextParamSets.EMPTY)));
        }
        return items;
    }

    /** The sound of a chest opened; null when this version has none. */
    @Nullable
    public static SoundEvent chestSound(boolean golden) {
        return BuiltInRegistries.SOUND_EVENT.get(id(golden ? "open_chest_golden" : "open_chest"));
    }

    /** The angler's value of one of its attributes: 0 where this version has none. */
    private static double attribute(LivingEntity angler, ResourceLocation id) {
        AttributeInstance value = BuiltInRegistries.ATTRIBUTE.getHolder(id).map(angler::getAttribute).orElse(null);
        return value == null ? 0.0D : value.getValue();
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }

    private static <T> T guard(Supplier<T> call, T none) {
        try {
            return call.get();
        } catch (RuntimeException | LinkageError e) {
            if (!broken) {
                broken = true;
                HandsOnFishing.LOGGER.warn("Stardew Fishing compatibility is off: this version of Stardew Fishing is not the one it was made for", e);
            }
            return none;
        }
    }

    /** Read once, the first time it is asked: the mod list is complete by then. */
    private static final class Loaded {
        static final boolean VALUE = ModList.get().isLoaded(MOD_ID);
    }
}
