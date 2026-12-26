package com.pockyl.handson_fishing.tackle;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.angler.FishTraits;
import com.pockyl.handson_fishing.compat.Aquaculture;
import com.pockyl.handson_fishing.compat.CatchPool;
import com.pockyl.handson_fishing.compat.NetherDepths;
import com.pockyl.handson_fishing.compat.Tide;
import com.pockyl.handson_fishing.rod.TackleStats;
import com.pockyl.handson_fishing.rod.TackleTable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Fishing in lava ({@code lava-fishing.md}): only with a lava-proof hook on the line's end ({@link TackleTable#LAVA}); the float
 * rides lava as it rides water ({@link WaterSurface}), and what comes is the lava's: Aquaculture's lava table as its own lava hook
 * reads it (which Lava Fishing fills with its fish, junk and treasure), else a fish of the mods that have lava fish for the spot
 * (Tide's, Starcatcher's, Nether Depths Upgrade's in the Nether, each an equal share) or junk and treasure of our tables. Nothing of ours lives in lava: without such a
 * mod lava gives no fish.
 */
public final class LavaRoll {
    /** Aquaculture's lava tables, rolled by its own bobber with a lava hook in lava ({@code nether} under a ceiling). */
    static final ResourceKey<LootTable> AQUACULTURE_LAVA = table(Aquaculture.MOD_ID, "gameplay/fishing/lava/fishing");
    static final ResourceKey<LootTable> AQUACULTURE_NETHER = table(Aquaculture.MOD_ID, "gameplay/fishing/nether/fishing");
    /** Tide's junk of lava (obsidian fragments, fish bones). */
    static final ResourceKey<LootTable> TIDE_JUNK = table(Tide.MOD_ID, "gameplay/fishing/junk_lava");
    /** Ours, vanilla's items only: what lava gives besides fish. */
    public static final ResourceKey<LootTable> JUNK = table(HandsOnFishing.MOD_ID, "gameplay/fishing/lava/junk");
    public static final ResourceKey<LootTable> TREASURE = table(HandsOnFishing.MOD_ID, "gameplay/fishing/lava/treasure");
    /** Fish, junk and treasure shares and their qualities (luck moves them), as Aquaculture's and Lava Fishing's lava tables. */
    private static final int FISH = 85;
    private static final int FISH_QUALITY = -1;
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

    /**
     * What comes from the lava under the tackle this roll. {@code tide} and {@code starcatcher}: those mods' lava fish for the
     * spot, read once a bite.
     */
    static List<ItemStack> roll(TackleEntity tackle, ServerLevel server, LootParams params, float luck, Supplier<CatchPool> tide,
            Supplier<CatchPool> starcatcher) {
        RandomSource random = tackle.randomSource();
        List<ItemStack> table = List.of();
        if (Aquaculture.loaded()) {
            ResourceKey<LootTable> id = server.dimensionType().hasCeiling() ? AQUACULTURE_NETHER : AQUACULTURE_LAVA;
            table = server.getServer().reloadableRegistries().getLootTable(id).getRandomItems(params);
        }
        boolean tableFish = !table.isEmpty() && FishTraits.isFish(table.get(0));
        if (!table.isEmpty() && !tableFish) {
            // Its junk or treasure (Lava Fishing's coal, promethium, netherite scrap).
            return table;
        }
        if (table.isEmpty() && share(luck, FISH, FISH_QUALITY) <= random.nextInt(total(luck))) {
            return junkOrTreasure(server, params, luck, random);
        }
        // A fish: of one of the mods with lava fish here, each an equal share.
        List<Supplier<List<ItemStack>>> sources = new ArrayList<>();
        if (tableFish) {
            List<ItemStack> fish = table;
            sources.add(() -> fish);
        }
        CatchPool tides = tide.get();
        if (!tides.isEmpty()) {
            sources.add(() -> one(tides.pick(random)));
        }
        CatchPool starcatchers = starcatcher.get();
        if (!starcatchers.isEmpty()) {
            sources.add(() -> one(starcatchers.pick(random)));
        }
        if (NetherDepths.loaded() && server.dimension() == Level.NETHER) {
            sources.add(() -> NetherDepths.fish(server, params));
        }
        List<ItemStack> fish = sources.isEmpty() ? List.of() : sources.get(random.nextInt(sources.size())).get();
        return fish.isEmpty() ? junkOrTreasure(server, params, luck, random) : fish;
    }

    private static List<ItemStack> one(ItemStack stack) {
        return stack.isEmpty() ? List.of() : List.of(stack);
    }

    /** Junk or treasure by their shares: Tide's lava junk with Tide, else ours; our treasure. */
    private static List<ItemStack> junkOrTreasure(ServerLevel server, LootParams params, float luck, RandomSource random) {
        int junk = share(luck, JUNK_SHARE, JUNK_QUALITY);
        int treasure = share(luck, TREASURE_SHARE, TREASURE_QUALITY);
        boolean isJunk = junk + treasure <= 0 || random.nextInt(junk + treasure) < junk;
        if (isJunk && Tide.loaded()) {
            List<ItemStack> tides = server.getServer().reloadableRegistries().getLootTable(TIDE_JUNK).getRandomItems(params);
            if (!tides.isEmpty()) {
                return tides;
            }
        }
        return server.getServer().reloadableRegistries().getLootTable(isJunk ? JUNK : TREASURE).getRandomItems(params);
    }

    /** A share moved by luck as a loot entry's weight by its quality. */
    private static int share(float luck, int weight, int quality) {
        return Math.max(Mth.floor(weight + quality * luck), 0);
    }

    private static int total(float luck) {
        return Math.max(1, share(luck, FISH, FISH_QUALITY) + share(luck, JUNK_SHARE, JUNK_QUALITY)
                + share(luck, TREASURE_SHARE, TREASURE_QUALITY));
    }

    private static ResourceKey<LootTable> table(String namespace, String path) {
        return ResourceKey.create(Registries.LOOT_TABLE, ResourceLocation.fromNamespaceAndPath(namespace, path));
    }
}
