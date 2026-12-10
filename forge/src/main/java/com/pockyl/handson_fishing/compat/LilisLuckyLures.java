package com.pockyl.handson_fishing.compat;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.fml.ModList;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.compat.lilis.LilisBridge;

/**
 * Lili's Lucky Lures, optional: its fish pools, floating debris and floating books on the water give their own catch to our rod
 * as to any other. A catch hooked by one of them brings up its loot too, and after three catches it is gone, as it is on a vanilla
 * hook. Its angler's hat and banner give luck as an effect, which our roll reads already. Answered by {@link LilisBridge} when it
 * is installed, nothing when it is not.
 */
public final class LilisLuckyLures {
    public static final String MOD_ID = "lilis_lucky_lures";

    private static volatile boolean broken;

    private LilisLuckyLures() {
    }

    public static boolean loaded() {
        return Loaded.VALUE && !broken;
    }

    /** A catch hooked at {@code hookedAt} is landed: what floats there gives the angler its own loot. */
    public static void landed(Vec3 hookedAt, Player angler) {
        if (!loaded()) {
            return;
        }
        try {
            LilisBridge.landed(hookedAt, angler);
        } catch (RuntimeException | LinkageError e) {
            if (!broken) {
                broken = true;
                HandsOnFishing.LOGGER.warn("Lili's Lucky Lures compatibility is off: this version of it is not the one it was made for", e);
            }
        }
    }

    /** Read once, the first time it is asked: the mod list is complete by then. */
    private static final class Loaded {
        static final boolean VALUE = ModList.get().isLoaded(MOD_ID);
    }
}
