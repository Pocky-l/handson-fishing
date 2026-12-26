package com.pockyl.handson_fishing.compat;

import net.minecraft.world.entity.player.Player;
import net.minecraftforge.fml.ModList;
import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.compat.artifacts.ArtifactsBridge;

/**
 * Artifacts, optional: its Angler's Hat gives our rod the levels of Luck of the Sea and Lure it gives a vanilla one (its game rules
 * say how many). It adds them inside vanilla's cast, which our rod never makes, so they are asked for here. Answered by
 * {@link ArtifactsBridge} when it is installed, 0 when it is not.
 */
public final class Artifacts {
    public static final String MOD_ID = "artifacts";
    private static final String HAT = "the Angler's Hat";
    private static final PartGuard GUARD = new PartGuard(MOD_ID, "Artifacts");

    private Artifacts() {
    }

    public static boolean loaded() {
        return Loaded.VALUE;
    }

    /** Levels of Luck of the Sea from what the angler wears. */
    public static int luck(@Nullable Player angler) {
        return loaded() && angler != null ? GUARD.ask(HAT, () -> ArtifactsBridge.luck(angler), 0) : 0;
    }

    /** Levels of Lure from what the angler wears. */
    public static int lure(@Nullable Player angler) {
        return loaded() && angler != null ? GUARD.ask(HAT, () -> ArtifactsBridge.lure(angler), 0) : 0;
    }

    /** Read once, the first time it is asked: the mod list is complete by then. */
    private static final class Loaded {
        static final boolean VALUE = ModList.get().isLoaded(MOD_ID);
    }
}
