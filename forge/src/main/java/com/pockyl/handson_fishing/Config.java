package com.pockyl.handson_fishing;

import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.config.ModConfig;
import org.joml.Vector3f;

import com.pockyl.handson_fishing.client.journal.BookPlace;
import com.pockyl.handson_fishing.hands.RodGrip;

/** The world's own settings for the fishing (a server config: every world keeps its own), and each player's look (client). */
public final class Config {
    private static final ForgeConfigSpec SPEC;
    private static final ForgeConfigSpec.BooleanValue TROPHY_WEIGHTS;
    private static final ForgeConfigSpec.BooleanValue HINTS;
    private static final ForgeConfigSpec.BooleanValue LOSE_FISH;
    private static final ForgeConfigSpec.BooleanValue FISH_LIFE;
    private static final ForgeConfigSpec CLIENT_SPEC;
    private static final ForgeConfigSpec.BooleanValue ROD_BACKDROP;
    private static final ForgeConfigSpec.DoubleValue VR_ROD_ANGLE;
    private static final ForgeConfigSpec.DoubleValue VR_ROD_BACK;
    private static final ForgeConfigSpec.DoubleValue VR_ROD_DOWN;
    private static final ForgeConfigSpec.DoubleValue VR_ROD_ASIDE;
    private static final ForgeConfigSpec.DoubleValue VR_ROD_SIZE;
    private static final ForgeConfigSpec.DoubleValue VR_CAST_EASE;
    private static final ForgeConfigSpec.DoubleValue VR_STRIKE_EASE;
    private static final ForgeConfigSpec.DoubleValue VR_CRANK_EASE;
    private static final ForgeConfigSpec.DoubleValue VR_HAPTICS;
    private static final ForgeConfigSpec.BooleanValue VR_CAST_LOG;
    private static final ForgeConfigSpec.DoubleValue VR_JOURNAL_SIZE;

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
        client.comment("Fishing with tracked hands (VR, standing). Read while playing: a change in this file shows in the hand at once.").push("vr");
        VR_ROD_ANGLE = client.comment("Degrees the rod is raised over the way the hand points.")
                .translation(HandsOnFishing.MOD_ID + ".configuration.vr.rod_tilt")
                .defineInRange("rod_tilt", 30.0D, -45.0D, 90.0D);
        VR_ROD_BACK = client.comment("Centimetres the rod's handle sits back from the controller's pointing tip: where your fist is.")
                .translation(HandsOnFishing.MOD_ID + ".configuration.vr.rod_back")
                .defineInRange("rod_back", (double) Math.round(RodGrip.HOLD.z() * 1000.0F) / 10.0D, -20.0D, 30.0D);
        VR_ROD_DOWN = client.comment("Centimetres the rod's handle sits under it.")
                .translation(HandsOnFishing.MOD_ID + ".configuration.vr.rod_down")
                .defineInRange("rod_down", (double) Math.round(RodGrip.HOLD.y() * 1000.0F) / 10.0D, -20.0D, 20.0D);
        VR_ROD_ASIDE = client.comment("Centimetres the rod's handle sits to the side of your other hand (below 0: away from it).")
                .translation(HandsOnFishing.MOD_ID + ".configuration.vr.rod_aside")
                .defineInRange("rod_aside", 0.0D, -20.0D, 20.0D);
        VR_ROD_SIZE = client.comment("The rod's size in the hand; 1 is a model pixel of a sixteenth of a block.")
                .translation(HandsOnFishing.MOD_ID + ".configuration.vr.rod_size")
                .defineInRange("rod_size", 0.62D, 0.3D, 1.2D);
        VR_CAST_EASE = client.comment("How much harder than it is a swing of the rod counts: bigger casts, and casts further, with less effort.")
                .translation(HandsOnFishing.MOD_ID + ".configuration.vr.cast_ease")
                .defineInRange("cast_ease", 1.0D, 0.5D, 3.0D);
        VR_STRIKE_EASE = client.comment("How much harder than it is a lift of the rod counts: bigger sets the hook with less effort.")
                .translation(HandsOnFishing.MOD_ID + ".configuration.vr.strike_ease")
                .defineInRange("strike_ease", 1.0D, 0.5D, 3.0D);
        VR_CRANK_EASE = client.comment("How much faster than it is a turn of the reel's crank counts: bigger reels as fast with slower turns.")
                .translation(HandsOnFishing.MOD_ID + ".configuration.vr.crank_ease")
                .defineInRange("crank_ease", 1.0D, 0.5D, 3.0D);
        VR_HAPTICS = client.comment("How strongly the controllers let the hands feel the rod, the line and the fish; 0 for nothing.")
                .translation(HandsOnFishing.MOD_ID + ".configuration.vr.haptics")
                .defineInRange("haptics", 1.0D, 0.0D, 2.0D);
        VR_CAST_LOG = client.comment("Write a line about every cast by hand into the log (how the swing was read), to find out why one flew wrong.")
                .translation(HandsOnFishing.MOD_ID + ".configuration.vr.cast_log")
                .define("cast_log", false);
        VR_JOURNAL_SIZE = client.comment("The open Angler's Journal's size in the air; pulling it with both hands sets this.")
                .translation(HandsOnFishing.MOD_ID + ".configuration.vr.journal_size")
                .defineInRange("journal_size", 1.0D, BookPlace.LEAST_SIZE, BookPlace.MOST_SIZE);
        client.pop();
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

    /** Degrees a rod in a tracked hand (VR) is raised over the way the hand points (client). */
    public static float vrRodAngle() {
        return (float) client(VR_ROD_ANGLE);
    }

    /** The size of the journal hung in the air for tracked hands (client). */
    public static float vrJournalSize() {
        return (float) client(VR_JOURNAL_SIZE);
    }

    /** The hands let go of the journal at this size: the next time it opens so. */
    public static void keepVrJournalSize(float size) {
        if (CLIENT_SPEC.isLoaded() && Math.abs(size - vrJournalSize()) > 0.005F) {
            VR_JOURNAL_SIZE.set(Math.round(size * 100.0F) / 100.0D);
            VR_JOURNAL_SIZE.save();
        }
    }

    /** Where the fist of a tracked hand is that the rod's handle runs through, as {@link RodGrip#HOLD} (client). */
    public static Vector3f vrRodHold() {
        return new Vector3f((float) client(VR_ROD_ASIDE), (float) client(VR_ROD_DOWN), (float) client(VR_ROD_BACK)).mul(0.01F);
    }

    /** The size of a rod in a tracked hand, 1 for the model's own (client). */
    public static float vrRodSize() {
        return (float) client(VR_ROD_SIZE);
    }

    /** How much harder than it is a swing, a lift and a turn of the crank by tracked hands count (client). */
    public static double vrCastEase() {
        return client(VR_CAST_EASE);
    }

    public static double vrStrikeEase() {
        return client(VR_STRIKE_EASE);
    }

    public static double vrCrankEase() {
        return client(VR_CRANK_EASE);
    }

    /** Whether every cast by a tracked hand is written into the log (client). */
    public static boolean vrCastLog() {
        return CLIENT_SPEC.isLoaded() && VR_CAST_LOG.get();
    }

    /** How strongly tracked hands feel the fishing, 0 for nothing (client). */
    public static float vrHaptics() {
        return (float) client(VR_HAPTICS);
    }

    private static double client(ForgeConfigSpec.DoubleValue value) {
        return CLIENT_SPEC.isLoaded() ? value.get() : value.getDefault();
    }

    /** The value, or its default before a world has loaded the config (a client, or the menu). */
    private static boolean value(ForgeConfigSpec.BooleanValue value) {
        return SPEC.isLoaded() ? value.get() : value.getDefault();
    }
}
