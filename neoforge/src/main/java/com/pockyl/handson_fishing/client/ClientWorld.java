package com.pockyl.handson_fishing.client;

import net.minecraft.client.Minecraft;
import net.minecraft.core.RegistryAccess;
import org.jetbrains.annotations.Nullable;

/**
 * 26.x lines: the client's world for common code that runs on both sides (NeoForge's sided provider is gone). Called only on the
 * client ({@code FMLEnvironment.getDist()}), so this class never loads on a dedicated server.
 */
public final class ClientWorld {
    private ClientWorld() {
    }

    /** The registries of the world the client is in, null on the title screen. */
    @Nullable
    public static RegistryAccess registries() {
        Minecraft minecraft = Minecraft.getInstance();
        return minecraft.level == null ? null : minecraft.level.registryAccess();
    }
}
