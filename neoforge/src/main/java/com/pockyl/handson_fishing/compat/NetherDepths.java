package com.pockyl.handson_fishing.compat;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.neoforged.fml.ModList;

import java.util.List;

/**
 * Nether Depths Upgrade, optional: its own lava rod is left as it is. On our rod, lava is fished with a lava-proof hook of another
 * mod (it has none); then its fish of the Nether come to our float in Nether lava, one more mod's share of the lava fish
 * ({@code tackle/LavaRoll}), from its own table as its rod rolls them there. Ids only, nothing of it is called. Outside the Nether
 * its lava gives cooked food, no fish, so it has no share there.
 */
public final class NetherDepths {
    public static final String MOD_ID = "netherdepthsupgrade";
    /** Its fish of Nether lava, the fish part of its Nether fishing table. */
    public static final ResourceKey<LootTable> NETHER_FISH = ResourceKey.create(Registries.LOOT_TABLE,
            ResourceLocation.fromNamespaceAndPath(MOD_ID, "gameplay/nether_fishing/fish"));

    private NetherDepths() {
    }

    public static boolean loaded() {
        return Loaded.VALUE;
    }

    /** One of its Nether fish for a roll in {@code level}'s lava; empty without the mod or outside the Nether. */
    public static List<ItemStack> fish(ServerLevel level, LootParams params) {
        if (!loaded() || level.dimension() != Level.NETHER) {
            return List.of();
        }
        return level.getServer().reloadableRegistries().getLootTable(NETHER_FISH).getRandomItems(params);
    }

    /** Read once, the first time it is asked: the mod list is complete by then. */
    private static final class Loaded {
        static final boolean VALUE = ModList.get().isLoaded(MOD_ID);
    }
}
