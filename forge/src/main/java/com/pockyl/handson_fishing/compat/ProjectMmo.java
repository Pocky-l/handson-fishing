package com.pockyl.handson_fishing.compat;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.player.ItemFishedEvent;
import net.minecraftforge.fml.ModList;

import com.pockyl.handson_fishing.compat.pmmo.PmmoBridge;

import java.util.function.Supplier;

/**
 * Project MMO, optional: a catch on our rod pays its fishing experience and runs its fishing perks, and a rod its packs keep from an
 * angler does not cast. Its handler takes the event of a fished item, so it alone is handed one, made for it and sent to nobody
 * else. Answered by {@link PmmoBridge} when it is installed.
 */
public final class ProjectMmo {
    public static final String MOD_ID = "pmmo";
    private static final PartGuard GUARD = new PartGuard(MOD_ID, "Project MMO");

    private ProjectMmo() {
    }

    public static boolean loaded() {
        return Loaded.VALUE;
    }

    /** Whether the angler's skills let them fish with this rod; if not, they are told what is missing. Asked on both sides. */
    public static boolean allows(Player angler, ItemStack rod) {
        return !loaded() || GUARD.ask("its rod requirements", () -> PmmoBridge.allows(angler, rod), true);
    }

    /**
     * The catch is landed: its experience and perks. False when it takes the catch away (a pack's own rule for fishing).
     * {@code event}: the event for it to read, made only when it is asked.
     */
    public static boolean landed(Player angler, ItemStack rod, Supplier<ItemFishedEvent> event) {
        return !loaded() || !(angler instanceof ServerPlayer) || GUARD.ask("its fishing experience", () -> PmmoBridge.landed(angler, rod, event.get()), true);
    }

    /** Read once, the first time it is asked: the mod list is complete by then. */
    private static final class Loaded {
        static final boolean VALUE = ModList.get().isLoaded(MOD_ID);
    }
}
