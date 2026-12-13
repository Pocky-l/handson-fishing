package com.pockyl.handson_fishing;

import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.config.ModConfig;

/** The world's own settings for the fishing (a server config: every world keeps its own), and each player's look (client). */
public final class Config {
    private static final ForgeConfigSpec SPEC;
    private static final ForgeConfigSpec.BooleanValue TROPHY_WEIGHTS;
    private static final ForgeConfigSpec.BooleanValue HINTS;
    private static final ForgeConfigSpec.BooleanValue LOSE_FISH;
    private static final ForgeConfigSpec.BooleanValue FISH_LIFE;
    private static final ForgeConfigSpec CLIENT_SPEC;
    private static final ForgeConfigSpec.BooleanValue ROD_BACKDROP;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        TROPHY_WEIGHTS = builder.comment("Every landed fish keeps its weight and stars, and is drawn in the world by its weight. Off: fish stay plain and stack.")
                .translation(HandsOnFishing.MOD_ID + ".configuration.trophy_weights")
                .define("trophy_weights", true);
        HINTS = builder.comment("Tell each player once, on the action bar, what their first casts teach: bait, the strike, a fish too strong for the rod, fillets.")
                .translation(HandsOnFishing.MOD_ID + ".configuration.hints")
                .define("hints", true);
        LOSE_FISH = builder.comment("A hooked fish gets away when the angler cranks on long at the line's top, or leaves the line slack for seconds. Off: a hooked fish is never lost.")
                .translation(HandsOnFishing.MOD_ID + ".configuration.lose_fish")
                .define("lose_fish", true);
        FISH_LIFE = builder.comment("Fish live in the water: schools, air gulps, bottom feeding, leaps and hunts near players, and quiet lakes get a few fish. Off: fish swim as their own mods make them (takes effect for fish loaded after the change).")
                .translation(HandsOnFishing.MOD_ID + ".configuration.fish_life")
                .define("fish_life", true);
        SPEC = builder.build();

        ForgeConfigSpec.Builder client = new ForgeConfigSpec.Builder();
        ROD_BACKDROP = client.comment("Darken the world behind the rod while it is built in the hands (Shift + use). Off: the world stays as it is, for packs whose other mods hide the rod behind the dark backdrop in first person.")
                .translation(HandsOnFishing.MOD_ID + ".configuration.rod_backdrop")
                .define("rod_backdrop", true);
        CLIENT_SPEC = client.build();
    }

    private Config() {
    }

    @SuppressWarnings("removal")
    public static void register() {
        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER, SPEC);
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, CLIENT_SPEC);
    }

    public static boolean trophyWeights() {
        return value(TROPHY_WEIGHTS);
    }

    public static boolean hints() {
        return value(HINTS);
    }

    public static boolean loseFish() {
        return value(LOSE_FISH);
    }

    public static boolean fishLife() {
        return value(FISH_LIFE);
    }

    /** Whether the rod's scene darkens the world behind it (client). */
    public static boolean rodBackdrop() {
        return CLIENT_SPEC.isLoaded() ? ROD_BACKDROP.get() : ROD_BACKDROP.getDefault();
    }

    /** The value, or its default before a world has loaded the config (a client, or the menu). */
    private static boolean value(ForgeConfigSpec.BooleanValue value) {
        return SPEC.isLoaded() ? value.get() : value.getDefault();
    }
}
