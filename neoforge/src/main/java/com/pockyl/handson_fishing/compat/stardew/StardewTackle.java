package com.pockyl.handson_fishing.compat.stardew;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DyedItemColor;
import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.rod.Stat;
import com.pockyl.handson_fishing.rod.TackleTable;

import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Stardew Fishing's five bobbers as floats of our rod: each known by its item id (no Stardew Fishing class is touched here) and given
 * our stats for what it did in the minigame ({@code tackle-balance.md}). They never wear on our rod. Each is drawn as
 * a float of its own ({@link #floatKind}) with a part in the bobber's colour.
 */
public final class StardewTackle {
    private static final String NS = "stardew_fishing";
    /** The treasure bobber: its chests come up more often ({@code compat/StardewFishing#chestChance}). */
    public static final String CHESTS = "feature." + HandsOnFishing.MOD_ID + ".chests";
    private static final String TREASURE = "treasure_bobber";

    /** A bobber: the float's painted colour while it is not dyed, and what it gives. */
    private record Bobber(int color, TackleTable.Part part) {
    }

    private static final Map<String, Bobber> BOBBERS = Map.of(
            // Fish slip away slower there: the line forgives; a clumsy thing to cast.
            "trap_bobber", new Bobber(0x9A9A9A, part(Stat.COMFORT, 2, Stat.CAST, -1)),
            // A bigger bar there: easier all round; fat, a nibble hardly moves it.
            "cork_bobber", new Bobber(0x8F4A2C, part(Stat.COMFORT, 1, Stat.CAST, 1, Stat.SENSITIVITY, -1)),
            // It tells what is on the line there: every touch felt; its pings are heard by the fish too.
            "sonar_bobber", new Bobber(0xD06A45, part(Stat.SENSITIVITY, 2, Stat.STEALTH, -1)),
            // It draws chests; bright red, and the fish see it.
            TREASURE, new Bobber(0xC02020, new TackleTable.Part(points(Stat.STEALTH, -1), List.of(CHESTS))),
            // Better fish there: bigger ones here; heavy for its size.
            "quality_bobber", new Bobber(0x22B5B0, part(Stat.TROPHY, 1, Stat.CAST, -1)));

    /** The float models of the bobbers: {@code stardew_} and the item's name without {@code _bobber}. */
    public static final List<String> FLOAT_MODELS = List.of("stardew_trap", "stardew_cork", "stardew_sonar", "stardew_treasure",
            "stardew_quality");

    private StardewTackle() {
    }

    /** What a bobber of Stardew Fishing's gives; null for any other item. */
    @Nullable
    public static TackleTable.Part bobber(Item item) {
        Bobber bobber = BOBBERS.get(path(item));
        return bobber == null ? null : bobber.part();
    }

    /** The float model of a bobber of Stardew Fishing's ({@link #FLOAT_MODELS}); null for any other item. */
    @Nullable
    public static String floatKind(Item item) {
        String path = path(item);
        return BOBBERS.containsKey(path) ? "stardew_" + path.substring(0, path.length() - "_bobber".length()) : null;
    }

    /** A bobber's painted colour: its dye, else its own; {@code otherwise} for any other item. */
    public static int floatColor(ItemStack stack, int otherwise) {
        Bobber bobber = BOBBERS.get(path(stack.getItem()));
        if (bobber == null) {
            return otherwise;
        }
        DyedItemColor dye = stack.get(DataComponents.DYED_COLOR);
        return dye == null ? bobber.color() : dye.rgb() & 0xFFFFFF;
    }

    /** Whether this float brings its treasure chests up more often. */
    public static boolean drawsChests(Item item) {
        return path(item).equals(TREASURE);
    }

    /** The item's path when it is Stardew Fishing's, "" for any other. */
    private static String path(Item item) {
        var id = BuiltInRegistries.ITEM.getKey(item);
        return NS.equals(id.getNamespace()) ? id.getPath() : "";
    }

    private static TackleTable.Part part(Object... pairs) {
        return new TackleTable.Part(points(pairs), List.of());
    }

    private static Map<Stat, Integer> points(Object... pairs) {
        EnumMap<Stat, Integer> map = new EnumMap<>(Stat.class);
        for (int i = 0; i < pairs.length; i += 2) {
            map.put((Stat) pairs[i], (Integer) pairs[i + 1]);
        }
        return Collections.unmodifiableMap(map);
    }
}
