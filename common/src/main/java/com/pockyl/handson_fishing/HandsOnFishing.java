package com.pockyl.handson_fishing;

import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;

import java.nio.file.Path;
import java.util.function.Predicate;

/** Constants and setup of the mod, the same on the client and the server. */
public final class HandsOnFishing {
    public static final String MOD_ID = "handson_fishing";
    public static final Logger LOGGER = LogUtils.getLogger();

    private static Predicate<String> modLoaded = id -> false;
    private static Path configDir = Path.of("config");

    private HandsOnFishing() {
    }

    @SuppressWarnings("removal")
    public static ResourceLocation id(String path) {
        return new ResourceLocation(MOD_ID, path);
    }

    /** Whether the mod with this id is installed: a fishing mod the stations are made for brings its stations with it. */
    public static boolean has(String modId) {
        return modLoaded.test(modId);
    }

    /** Where the game keeps its config files. */
    public static Path configDir() {
        return configDir;
    }

    /**
     * Called during mod setup on both sides, with the loader's answer to "is this mod installed" and its config folder. The
     * stations are made here, the same on the server and the client.
     */
    public static void init(Predicate<String> isModLoaded, Path configDirectory) {
        modLoaded = isModLoaded;
        configDir = configDirectory;
    }
}
