package com.pockyl.handson_fishing.compat.hybridaquatic;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.rod.HookKind;
import com.pockyl.handson_fishing.rod.Stat;
import com.pockyl.handson_fishing.rod.TackleTable;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;

/**
 * Hybrid Aquatic's five hooks as parts of our rod, known by id (no class of Hybrid Aquatic's is touched). On their own they ride
 * a vanilla rod from the off hand, with Tide a Tide rod fitted at its angling table; both rods are retired, so here they go on
 * our hook slot, each drawn with a flat hook made for it. The barbed and glowing hooks bring fish sooner by day and by night, the
 * magnetic one treasure; the CreeperMagnet and ominous hooks call a creeper and Karkinos out of the water at the strike and are
 * used up ({@code compat.md}, "Hybrid Aquatic").
 */
public final class HybridAquaticTackle {
    public static final String NS = "hybrid_aquatic";
    /** The barbed hook: by day a fish comes sooner. */
    public static final String DAY_BITE = feature("day_bite");
    /** The glowing hook: at night a fish comes sooner. */
    public static final String NIGHT_BITE = feature("night_bite");
    /** The CreeperMagnet hook: a creeper comes up instead of the catch. */
    public static final String CALLS_CREEPER = feature("calls_creeper");
    /** The ominous hook: Karkinos comes up instead of the catch. */
    public static final String CALLS_KARKINOS = feature("calls_karkinos");
    /**
     * The wait in the hook's hours against the rest of the day: as two bite points, near Hybrid Aquatic's own 75 ticks off
     * vanilla's wait of 100 to 600.
     */
    static final float HOURS_WAIT = 0.8F;

    /** A hook: our kind for it (its model's name), what it gives, and the creature it calls up (null for none). */
    private record Hook(HookKind kind, TackleTable.Part part, @Nullable ResourceLocation calls) {
    }

    private static final Map<String, Hook> HOOKS = Map.of(
            // Iron nuggets with barbs: quicker by day, as on Hybrid Aquatic's own rod.
            "barbed_hook", new Hook(kind("barbed"), features(DAY_BITE), null),
            // Glow ink: quicker at night.
            "glowing_hook", new Hook(kind("glowing"), features(NIGHT_BITE), null),
            // A magnet: treasure comes to it (its own +27 luck would bring nothing else); the fish mind the iron.
            "magnetic_hook", new Hook(kind("magnetic"), part(Stat.LUCK, 2, Stat.STEALTH, -1), null),
            "creepermagnet_hook", new Hook(kind("creepermagnet"), features(CALLS_CREEPER), id("minecraft", "creeper")),
            "ominous_hook", new Hook(kind("ominous"), features(CALLS_KARKINOS), id(NS, "karkinos")));

    /** The hook models made for its hooks, {@code item/rod/hook/<name>}. */
    public static final List<String> HOOK_MODELS = HOOKS.values().stream().map(hook -> hook.kind().name()).sorted().toList();

    private HybridAquaticTackle() {
    }

    /** Its hook this item is, null for any other. */
    @Nullable
    public static HookKind hook(Item item) {
        Hook hook = HOOKS.get(path(item));
        return hook == null ? null : hook.kind();
    }

    /** Our kind for its hook of this item path ({@code "ominous_hook"}), null for none: for the tests. */
    @Nullable
    public static HookKind kindOf(String itemPath) {
        Hook hook = HOOKS.get(itemPath);
        return hook == null ? null : hook.kind();
    }

    /** What one of the hook models made for its hooks gives; null for any other name. */
    @Nullable
    public static TackleTable.Part hookPart(String name) {
        Hook hook = byName(name);
        return hook == null ? null : hook.part();
    }

    /** The creature a hook of this kind calls out of the water at the strike; null when it calls none. */
    @Nullable
    public static ResourceLocation calls(HookKind kind) {
        Hook hook = byName(kind.name());
        return hook == null ? null : hook.calls();
    }

    /** How many times as long the wait is with these features in this hour: shorter in the hook's own, else as it is. */
    public static float waitScale(List<String> features, boolean day, boolean night) {
        return features.contains(DAY_BITE) && day || features.contains(NIGHT_BITE) && night ? HOURS_WAIT : 1.0F;
    }

    @Nullable
    private static Hook byName(String name) {
        if (!name.startsWith(NS)) {
            return null;
        }
        for (Hook hook : HOOKS.values()) {
            if (hook.kind().name().equals(name)) {
                return hook;
            }
        }
        return null;
    }

    /** The item's path when it is Hybrid Aquatic's, "" for any other. */
    private static String path(Item item) {
        ResourceLocation id = ForgeRegistries.ITEMS.getKey(item);
        return id != null && NS.equals(id.getNamespace()) ? id.getPath() : "";
    }

    private static HookKind kind(String name) {
        return new HookKind(NS + "_" + name, 0.0D, 0, 0, null);
    }

    @SuppressWarnings("removal")
    private static ResourceLocation id(String namespace, String path) {
        return new ResourceLocation(namespace, path);
    }

    private static String feature(String name) {
        return "feature." + HandsOnFishing.MOD_ID + "." + name;
    }

    private static TackleTable.Part features(String... features) {
        return new TackleTable.Part(Map.of(), List.of(features));
    }

    private static TackleTable.Part part(Object... pairs) {
        EnumMap<Stat, Integer> map = new EnumMap<>(Stat.class);
        for (int i = 0; i < pairs.length; i += 2) {
            map.put((Stat) pairs[i], (Integer) pairs[i + 1]);
        }
        return new TackleTable.Part(java.util.Collections.unmodifiableMap(map), List.of());
    }
}
