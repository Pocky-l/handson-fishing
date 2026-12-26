package com.pockyl.handson_fishing.tackle;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.angler.FishTraits;
import com.pockyl.handson_fishing.compat.Aquaculture;
import com.pockyl.handson_fishing.rod.TackleStats;
import com.pockyl.handson_fishing.rod.TackleTable;

import java.util.List;

/**
 * Fishing in lava ({@code lava-fishing.md}): only with a lava-proof hook on the line's end ({@link TackleTable#LAVA}); the float
 * rides lava as it rides water ({@link WaterSurface}), and what comes is the lava's: Aquaculture's lava table as its own lava hook
 * reads it (which an addon with lava hooks fills with its fish, junk and treasure), else junk and treasure of our tables. Nothing
 * of ours lives in lava: without such an addon lava gives no fish.
 */
public final class LavaRoll {
    /** Aquaculture's lava tables, rolled by its own bobber with a lava hook in lava ({@code nether} under a ceiling). */
    static final ResourceKey<LootTable> AQUACULTURE_LAVA = table(Aquaculture.MOD_ID, "gameplay/fishing/lava/fishing");
    static final ResourceKey<LootTable> AQUACULTURE_NETHER = table(Aquaculture.MOD_ID, "gameplay/fishing/nether/fishing");
    /** Ours, vanilla's items only: what lava gives besides fish. */
    public static final ResourceKey<LootTable> JUNK = table(HandsOnFishing.MOD_ID, "gameplay/fishing/lava/junk");
    public static final ResourceKey<LootTable> TREASURE = table(HandsOnFishing.MOD_ID, "gameplay/fishing/lava/treasure");
    /** Junk and treasure shares and their qualities (luck moves them), as Aquaculture's lava tables. */
    private static final int JUNK_SHARE = 10;
    private static final int JUNK_QUALITY = -2;
    private static final int TREASURE_SHARE = 5;
    private static final int TREASURE_QUALITY = 2;

    private LavaRoll() {
    }

    /** Whether this tackle fishes lava: a lava-proof hook on the line's end (a spoon takes the end, and is none). */
    public static boolean fishes(TackleEntity tackle) {
        return !tackle.spoon() && tackle.stats().features().contains(TackleTable.LAVA);
    }

    /** Whether a rod as built fishes lava (its hook; a spoon on it takes the line's end). */
    public static boolean fishes(ItemStack rod) {
        return !CatchRoll.hook(rod).isNone() && TackleStats.of(rod).features().contains(TackleTable.LAVA);
    }

    /**
     * The tackle came to lava without a lava-proof hook: it hisses and smokes and the line comes in at once, nothing lost; the
     * angler is told why. Server only.
     */
    static void refuse(TackleEntity tackle) {
        if (tackle.level() instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.LARGE_SMOKE, tackle.getX(), tackle.getY() + 0.1D, tackle.getZ(), 6, 0.1D, 0.05D, 0.1D, 0.02D);
            server.sendParticles(ParticleTypes.LAVA, tackle.getX(), tackle.getY() + 0.1D, tackle.getZ(), 2, 0.05D, 0.0D, 0.05D, 0.0D);
            server.playSound(null, tackle.getX(), tackle.getY(), tackle.getZ(), SoundEvents.FIRE_EXTINGUISH, SoundSource.NEUTRAL, 0.6F,
                    1.6F + tackle.randomSource().nextFloat() * 0.3F);
        }
        Player holder = tackle.angler();
        if (holder != null) {
            holder.displayClientMessage(Component.translatable("message." + HandsOnFishing.MOD_ID + ".lava_hook"), true);
        }
        tackle.retrieve();
    }

    /** What comes from the lava under the tackle this roll. */
    static List<ItemStack> roll(TackleEntity tackle, ServerLevel server, LootParams params, float luck) {
        RandomSource random = tackle.randomSource();
        List<ItemStack> table = List.of();
        if (Aquaculture.loaded()) {
            ResourceKey<LootTable> id = server.dimensionType().hasCeiling() ? AQUACULTURE_NETHER : AQUACULTURE_LAVA;
            table = server.getServer().reloadableRegistries().getLootTable(id).getRandomItems(params);
        }
        // Its table's fish, junk or treasure (an addon's); with nothing there, junk and treasure of ours.
        return table.isEmpty() ? junkOrTreasure(server, params, luck, random) : table;
    }

    /** Junk or treasure by their shares, of our tables. */
    private static List<ItemStack> junkOrTreasure(ServerLevel server, LootParams params, float luck, RandomSource random) {
        int junk = share(luck, JUNK_SHARE, JUNK_QUALITY);
        int treasure = share(luck, TREASURE_SHARE, TREASURE_QUALITY);
        boolean isJunk = junk + treasure <= 0 || random.nextInt(junk + treasure) < junk;
        return server.getServer().reloadableRegistries().getLootTable(isJunk ? JUNK : TREASURE).getRandomItems(params);
    }

    /** A share moved by luck as a loot entry's weight by its quality. */
    private static int share(float luck, int weight, int quality) {
        return Math.max(Mth.floor(weight + quality * luck), 0);
    }

    private static ResourceKey<LootTable> table(String namespace, String path) {
        return ResourceKey.create(Registries.LOOT_TABLE, Identifier.fromNamespaceAndPath(namespace, path));
    }
}
