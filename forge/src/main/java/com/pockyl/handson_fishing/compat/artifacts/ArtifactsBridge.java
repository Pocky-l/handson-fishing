package com.pockyl.handson_fishing.compat.artifacts;

import artifacts.registry.ModGameRules;
import artifacts.registry.ModItems;
import net.minecraft.world.entity.player.Player;

import com.pockyl.handson_fishing.compat.Artifacts;

/** Artifacts' own calls, behind {@link Artifacts}: the only class that touches the mod. */
public final class ArtifactsBridge {
    private ArtifactsBridge() {
    }

    public static int luck(Player angler) {
        return hat(angler) ? ModGameRules.ANGLERS_HAT_LUCK_OF_THE_SEA_LEVEL_BONUS.get() : 0;
    }

    public static int lure(Player angler) {
        return hat(angler) ? ModGameRules.ANGLERS_HAT_LURE_LEVEL_BONUS.get() : 0;
    }

    private static boolean hat(Player angler) {
        return ModItems.ANGLERS_HAT.get().isEquippedBy(angler);
    }
}
