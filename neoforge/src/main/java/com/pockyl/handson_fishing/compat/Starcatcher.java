package com.pockyl.handson_fishing.compat;

import com.google.gson.JsonElement;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.angler.FishGuide;
import com.pockyl.handson_fishing.angler.FishTraits;
import com.pockyl.handson_fishing.compat.starcatcher.StarcatcherBridge;
import com.pockyl.handson_fishing.compat.starcatcher.StarcatcherRods;
import com.pockyl.handson_fishing.compat.starcatcher.StarcatcherTackle;
import com.pockyl.handson_fishing.compat.starcatcher.StarcatcherTooltips;
import com.pockyl.handson_fishing.rod.HookKind;
import com.pockyl.handson_fishing.rod.TackleTable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Starcatcher, optional: its fish come to our hook by its own chances for the spot, get our weights from its sizes, swim in as
 * its stand-in fish (one entity that wears its fish item), and a catch on our rod is written into its fishing guide. Answered by
 * {@link StarcatcherBridge} when Starcatcher is installed, with "none" when it is not; every bridge call goes through
 * {@link #guard}: a part of it that this version of Starcatcher cannot do is off alone, the rest stays. Its hooks, bobbers and
 * baits ({@link StarcatcherTackle}) are known by their ids and call nothing of Starcatcher's. The stand-in is handled here with the
 * game's own calls (its fish is the item it wears).
 * Its trophies, secrets and messages in a bottle come to our hook as it gives them ({@link #first}); a bucket on our hook brings a
 * fish home alive ({@link #liveBait}); what its hats, charms and potions do is done on our rod ({@link #effects}).
 */
public final class Starcatcher {
    public static final String MOD_ID = "starcatcher";
    /** The one fish entity of Starcatcher's, which wears its fish item. */
    private static final ResourceLocation STAND_IN = ResourceLocation.fromNamespaceAndPath(MOD_ID, "fish");
    /** Starcatcher's own fish, which have no entity of their own name: they swim as the stand-in. */
    private static final TagKey<Item> OWN_FISH = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(MOD_ID, "starcaught_fishable_fish"));
    /** Its bait tag, which also names other mods' baits (Alex's Mobs' maggots, Fish of Thieves' worms). */
    private static final TagKey<Item> BAITS = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(MOD_ID, "baits"));

    /** The parts that failed, each named in the log once. */
    private static final Set<String> FAILED = ConcurrentHashMap.newKeySet();
    /** Those of them that this version of Starcatcher does not have (a missing class or method): not tried again. */
    private static final Set<String> OFF = ConcurrentHashMap.newKeySet();

    private Starcatcher() {
    }

    public static boolean loaded() {
        return Loaded.VALUE;
    }

    /**
     * Its retired rods out of the creative tabs and rebuilt as ours in anglers' inventories, and (on a client) its minigame's
     * tooltips left off its tackle.
     */
    public static void register(IEventBus modBus) {
        if (!loaded()) {
            return;
        }
        modBus.addListener(StarcatcherRods::hideFromTabs);
        NeoForge.EVENT_BUS.addListener(StarcatcherRods::onPlayerTick);
        if (FMLEnvironment.dist == Dist.CLIENT) {
            NeoForge.EVENT_BUS.addListener(EventPriority.LOW, StarcatcherTooltips::onTooltip);
        }
    }

    /** Whether the item is one of Starcatcher's rods, retired: none without Starcatcher. */
    public static boolean isRod(Item item) {
        return loaded() && guard("its rods", () -> StarcatcherBridge.isRod(item), false);
    }

    /** Its rods, one of each, retired from tabs and recipe viewers; none without Starcatcher. */
    public static List<ItemStack> rods() {
        return loaded() ? guard("its rods", () -> StarcatcherBridge.rods().stream().map(ItemStack::new).toList(), List.of())
                : List.of();
    }

    /** The hook, bobber and bait on one of its rods, in that order. */
    public static List<ItemStack> rodTackle(ItemStack rod) {
        return loaded() ? guard("its rods' tackle", () -> StarcatcherBridge.tackle(rod), List.of()) : List.of();
    }

    /** Our rod in place of one of its rods (loot), its tackle on it; null for any other stack. */
    @Nullable
    public static ItemStack replacement(ItemStack stack) {
        return isRod(stack.getItem()) ? StarcatcherRods.rebuild(stack, spare -> {
        }) : null;
    }

    /** Leaves the recipes of its retired rods out of the recipes being loaded. */
    public static void dropRodRecipes(Map<ResourceLocation, JsonElement> recipes) {
        if (loaded()) {
            attempt("its rods' recipes", () -> StarcatcherRods.dropRecipes(recipes));
        }
    }

    /** Its hook a stack is, null when it is none (or Starcatcher is not installed). */
    @Nullable
    public static HookKind hook(ItemStack stack) {
        return loaded() ? StarcatcherTackle.hook(stack.getItem()) : null;
    }

    /** What one of the hooks drawn for its hooks gives, null for any other hook name. */
    @Nullable
    public static TackleTable.Part hookPart(String name) {
        return loaded() ? StarcatcherTackle.hookPart(name) : null;
    }

    /** What its bobber gives on our float slot, null for any other stack. */
    @Nullable
    public static TackleTable.Part bobberPart(ItemStack bobber) {
        return loaded() ? StarcatcherTackle.bobber(bobber.getItem()) : null;
    }

    /** What its bait gives on our hook, null for any other stack. */
    @Nullable
    public static TackleTable.Part baitPart(ItemStack bait) {
        if (!loaded()) {
            return null;
        }
        TackleTable.Part own = StarcatcherTackle.bait(bait.getItem());
        return own == null && otherBait(bait) ? StarcatcherTackle.otherBait() : own;
    }

    /**
     * Another mod's bait that Starcatcher takes on its rod (its tag): it goes on our hook too. Vanilla's items in that tag (the
     * bucket, the skull) and its own baits are handled by name.
     */
    public static boolean otherBait(ItemStack stack) {
        if (!loaded() || !stack.is(BAITS)) {
            return false;
        }
        String namespace = BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace();
        return !"minecraft".equals(namespace) && !MOD_ID.equals(namespace);
    }

    /** The float model its bobber is drawn with; {@code otherwise} for any other stack. */
    public static String floatKind(ItemStack bobber, String otherwise) {
        String kind = loaded() ? StarcatcherTackle.floatKind(bobber.getItem()) : null;
        return kind == null ? otherwise : kind;
    }

    /** Its bobber's colour on our float; {@code otherwise} for any other stack. */
    public static int floatColor(ItemStack bobber, int otherwise) {
        return loaded() ? StarcatcherTackle.floatColor(bobber.getItem(), otherwise) : otherwise;
    }

    /**
     * Starcatcher's fish of the kinds {@code takes} (a spoon's predators) by its own chances for the spot, the bait on our hook
     * counted as its bait, read once for a bite. Fish Tide knows are left to Tide, Aquaculture's to vanilla's table. None without
     * Starcatcher or when no such fish of its lives there.
     */
    public static CatchPool pool(Entity tackle, Player angler, ItemStack rod, ItemStack bait, Predicate<Item> takes) {
        return loaded() ? guard("its fish of the spot", () -> StarcatcherBridge.pool(tackle, angler, rod, bait, takes), CatchPool.NONE)
                : CatchPool.NONE;
    }

    /**
     * What Starcatcher gives before any fish for this bite: a trophy the angler has earned, a secret or an extra of the place, a
     * message in a bottle. Empty without Starcatcher or when none comes.
     */
    public static ItemStack first(Entity tackle, Player angler, ItemStack rod, ItemStack bait) {
        return loaded() ? guard("its trophies, secrets and messages", () -> StarcatcherBridge.first(tackle, angler, rod, bait),
                ItemStack.EMPTY) : ItemStack.EMPTY;
    }

    /**
     * What the angler wears and has drunk does to fishing on our rod (Starcatcher's hats, charms and potions), with the golden
     * chances of its tackle on {@code rod}; nothing without Starcatcher.
     */
    public static CatchEffects effects(@Nullable Player angler, ItemStack rod) {
        return loaded() && angler != null ? guard("its hats, charms and potions", () -> StarcatcherBridge.effects(angler, rod),
                CatchEffects.NONE) : CatchEffects.NONE;
    }

    /**
     * Whether a stack on our bait slot is Starcatcher's way to bring a fish home alive: an empty bucket. No fish eats it (it is no
     * bait to the wait), and a fish landed with it on the hook goes into it.
     */
    public static boolean liveBait(ItemStack stack) {
        return loaded() && stack.is(Items.BUCKET);
    }

    /**
     * Whether a stack is one of Starcatcher's baits that our bait tag cannot name: a wither skeleton skull, which calls its Wither
     * out of the water (vanilla's item, a bait only with Starcatcher installed). Its lilac minnow is in the tag.
     */
    public static boolean summoningBait(ItemStack stack) {
        return loaded() && stack.is(Items.WITHER_SKELETON_SKULL);
    }

    /** The picture of a catch that does not show itself until it is lifted out; empty without Starcatcher. */
    public static ItemStack unknownCatch() {
        return loaded() ? guard("its hidden catch", StarcatcherBridge::unknownCatch, ItemStack.EMPTY) : ItemStack.EMPTY;
    }

    /**
     * The catch with a fish of vanilla's (one Tide left as vanilla's, with Tide) rolled again among Starcatcher's ({@link #pool},
     * read only when it is asked). Unchanged without Starcatcher, for any other catch, or when no such fish lives there.
     */
    public static List<ItemStack> reroll(List<ItemStack> loot, Supplier<CatchPool> pool, RandomSource random) {
        if (!loaded() || loot.isEmpty() || !Tide.vanillaFish(loot.get(0).getItem())) {
            return loot;
        }
        ItemStack fish = guard("its fish of the spot", () -> pool.get().pick(random), ItemStack.EMPTY);
        if (fish.isEmpty()) {
            return loot;
        }
        List<ItemStack> rolled = new ArrayList<>(loot);
        rolled.set(0, fish);
        return rolled;
    }

    /** Starcatcher's sizes of a kind as our weights, null when it has none for it. */
    @Nullable
    public static FishTraits.Weights weights(Item kind) {
        return loaded() ? guard("its sizes", () -> StarcatcherBridge.weights(kind), null) : null;
    }

    /** Starcatcher's fish registry as it is now (a new one after each reload and login), for the journal; null without it. */
    @Nullable
    public static Object journalSource() {
        return loaded() ? guard("its fish in the journal", StarcatcherBridge::source, null) : null;
    }

    /** Starcatcher's fish of the water that come to our rod, each with where and when its guide says it comes; none without it. */
    public static List<FishGuide.Entry> journal() {
        return loaded() ? guard("its fish in the journal", StarcatcherBridge::journal, List.of()) : List.of();
    }

    /**
     * A catch landed on our rod, before it goes into the inventory: its size, weight and rank as Starcatcher keeps them (from our
     * weight), its guide entry and counts, its tournaments' score; a golden catch by its chances, a fish into the bucket on the
     * hook, a creature out of the water at {@code at}. {@code first}: the catch that was fought.
     */
    public static LandedCatch landed(ServerPlayer angler, ItemStack rod, ItemStack fish, Vec3 at, int ticks, boolean perfect, boolean first) {
        return loaded() ? guard("its landing", () -> StarcatcherBridge.landed(angler, rod, fish, at, ticks, perfect, first),
                LandedCatch.NONE) : LandedCatch.NONE;
    }

    /**
     * The rod template this fish guards, brought up with it now and then ({@link com.pockyl.handson_fishing.rod.RodSkins}); empty for
     * none. {@code perfect}: a fish of the most stars always brings it.
     */
    public static ItemStack template(ServerPlayer angler, ItemStack fish, boolean perfect) {
        return loaded() ? guard("its rod templates", () -> StarcatcherBridge.template(angler, fish, perfect), ItemStack.EMPTY) : ItemStack.EMPTY;
    }

    /** Whether Starcatcher's own tooltip shows this fish's size and weight (its caught-fish info is on the item). */
    public static boolean showsWeight(ItemStack fish) {
        return loaded() && guard("its fish's size and weight", () -> StarcatcherBridge.hasCaughtInfo(fish), false);
    }

    /** The stand-in entity a fish of Starcatcher's swims as, when it has none of its own. */
    public static Optional<EntityType<?>> standIn(Item kind) {
        if (!loaded() || !new ItemStack(kind).is(OWN_FISH)) {
            return Optional.empty();
        }
        return BuiltInRegistries.ENTITY_TYPE.getOptional(STAND_IN);
    }

    /** The fish a stand-in wears, as one fresh item; empty for any other entity. */
    public static ItemStack wornFish(Entity entity) {
        if (!isStandIn(entity)) {
            return ItemStack.EMPTY;
        }
        ItemStack worn = ((LivingEntity) entity).getItemBySlot(EquipmentSlot.CHEST);
        return worn.isEmpty() ? ItemStack.EMPTY : new ItemStack(worn.getItem());
    }

    /** A stand-in made to wear this kind (before it is in the world, so it does not pick one of its own). */
    public static void dress(Entity entity, Item kind) {
        if (isStandIn(entity)) {
            ((LivingEntity) entity).setItemSlot(EquipmentSlot.CHEST, new ItemStack(kind));
        }
    }

    /** Whether {@code entity} is Starcatcher's one fish entity, dressed as each of its kinds by the fish it wears. */
    public static boolean isStandIn(Entity entity) {
        return loaded() && entity instanceof LivingEntity && STAND_IN.equals(BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()));
    }

    /** Does one part of the compatibility that nothing else waits for; whether it was done. */
    public static boolean attempt(String part, Runnable call) {
        return guard(part, () -> {
            call.run();
            return true;
        }, false);
    }

    /** For the tests: the parts of the compatibility that failed since the game started. */
    public static Set<String> failed() {
        return Set.copyOf(FAILED);
    }

    /** For the tests: {@code part} as if it had never failed. */
    public static void forgetFailure(String part) {
        FAILED.remove(part);
        OFF.remove(part);
    }

    /**
     * One part of the compatibility, {@code none} when it fails. Only that part: a call this version of Starcatcher does not have is
     * not made again, one that failed on what it was given is; the log says so once for each part.
     */
    private static <T> T guard(String part, Supplier<T> call, T none) {
        if (OFF.contains(part)) {
            return none;
        }
        try {
            return call.get();
        } catch (LinkageError e) {
            OFF.add(part);
            if (FAILED.add(part)) {
                HandsOnFishing.LOGGER.warn("Starcatcher {}: {} will not work on our rod, this version is not one we know. Everything else"
                        + " of Starcatcher's stays on", version(), part, e);
            }
        } catch (RuntimeException e) {
            if (FAILED.add(part)) {
                HandsOnFishing.LOGGER.warn("Starcatcher {}: {} failed on our rod (said once). Everything else of Starcatcher's stays on",
                        version(), part, e);
            }
        }
        return none;
    }

    private static String version() {
        return ModList.get().getModContainerById(MOD_ID).map(mod -> mod.getModInfo().getVersion().toString()).orElse("");
    }

    /** Read once, the first time it is asked: the mod list is complete by then. */
    private static final class Loaded {
        static final boolean VALUE = ModList.get().isLoaded(MOD_ID);
    }
}
