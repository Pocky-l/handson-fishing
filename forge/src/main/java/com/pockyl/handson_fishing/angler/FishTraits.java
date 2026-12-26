package com.pockyl.handson_fishing.angler;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.mojang.logging.LogUtils;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.Mth;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import com.pockyl.handson_fishing.compat.Aquaculture;
import com.pockyl.handson_fishing.compat.Starcatcher;
import com.pockyl.handson_fishing.compat.Tide;
import com.pockyl.handson_fishing.tackle.LiveFish;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * How heavy each kind of fish grows, and where the journal lists it. Data first:
 * {@code data/<namespace>/handson_fishing/fish/<item>.json} names the item {@code <namespace>:<item>}, gives {@code min_weight} and
 * {@code max_weight} in pounds and, if it likes, the {@code habitat} (a word of {@link FishGuide.Habitat}) and a {@code place} (the
 * translation key of a word shown for it); {@code docs/fish-data-packs.md} tells pack makers. Ours ship for vanilla's fish and
 * for mods whose fish carry no weights. Then Aquaculture's own weights, when it is installed, then Tide's and Starcatcher's sizes as weights. Any
 * other fish of {@code #minecraft:fishes} is weighed by its creature's size ({@link #bySize}). The server sends its data to each
 * player, so a fish is drawn at the same size on every screen.
 */
public final class FishTraits {
    /** A kind's lightest and heaviest weight, in pounds. */
    public record Weights(double min, double max) {
        void write(FriendlyByteBuf buffer) {
            buffer.writeDouble(min);
            buffer.writeDouble(max);
        }

        static Weights read(FriendlyByteBuf buffer) {
            return new Weights(buffer.readDouble(), buffer.readDouble());
        }
    }

    /** Where the journal lists a kind: its water, and the translation key of a word for the place ("" for none). */
    public record Listing(FishGuide.Habitat habitat, String place) {
        void write(FriendlyByteBuf buffer) {
            buffer.writeEnum(habitat);
            buffer.writeUtf(place);
        }

        static Listing read(FriendlyByteBuf buffer) {
            return new Listing(buffer.readEnum(FishGuide.Habitat.class), buffer.readUtf());
        }
    }

    /** What the data says: the weights, and the kinds the journal lists for it. */
    private record Data(Map<Item, Weights> weights, Map<Item, Listing> listed) {
    }

    /** The lightest a fish is weighed at, pounds: weights are kept to a hundredth (vanilla's tropical fish's smallest). */
    public static final double LIGHTEST = 0.01D;
    /** A fish nothing says the weight of, with no creature to measure or one of a cod's size: a middling fish. */
    public static final Weights DEFAULT = new Weights(0.5D, 12.0D);
    /** The room a cod's body takes, blocks: what {@link #DEFAULT} weighs. */
    private static final double COD_BODY = 0.5D * 0.5D * 0.3D;
    /** How many times lighter and heavier than {@link #DEFAULT} a fish measured by its body is at most. */
    private static final double SMALL = 0.05D;
    private static final double BIG = 50.0D;
    private static final String FOLDER = "handson_fishing/fish";
    private static final Gson GSON = new GsonBuilder().create();
    private static final Logger LOGGER = LogUtils.getLogger();

    /** The data packs' word: the server's own, or what the server sent this client. */
    private static volatile Data data = new Data(Map.of(), Map.of());
    /** Server: the places the data files state, a null habitat where one says none. */
    private static volatile Map<Item, Listing> stated = Map.of();
    /** Weights by the body, measured once a kind: a creature's size is fixed. */
    private static final Map<Item, Weights> MEASURED = new ConcurrentHashMap<>();

    private FishTraits() {
    }

    /** The weights of a kind of fish; null for what is no fish. */
    @Nullable
    public static Weights of(Item kind) {
        Weights weights = data.weights().get(kind);
        if (weights != null) {
            return weights;
        }
        weights = Aquaculture.weights(kind);
        if (weights != null) {
            return weights;
        }
        weights = Tide.weights(kind);
        if (weights != null) {
            return weights;
        }
        weights = Starcatcher.weights(kind);
        if (weights != null) {
            return weights;
        }
        return new ItemStack(kind).is(ItemTags.FISHES) ? MEASURED.computeIfAbsent(kind, FishTraits::bySize) : null;
    }

    /** Whether the stack is a fish on our rod: one of {@code #minecraft:fishes}, or one the data gives weights to. */
    public static boolean isFish(ItemStack stack) {
        return stack.is(ItemTags.FISHES) || data.weights().containsKey(stack.getItem());
    }

    /**
     * The weights of a fish nobody wrote down: {@link #DEFAULT} for a body as big as a cod's, as many times lighter or heavier as its
     * creature's body is smaller or bigger, so a shark is no minnow.
     */
    public static Weights bySize(Item kind) {
        return LiveFish.ownType(kind).map(EntityType::getDimensions).map(body -> {
            double times = Mth.clamp(body.width * body.width * body.height / COD_BODY, SMALL, BIG);
            return new Weights(DEFAULT.min() * times, DEFAULT.max() * times);
        }).orElse(DEFAULT);
    }

    /** Whether data, Aquaculture, Tide or Starcatcher says this kind's weights (not only the default of a fish). */
    public static boolean known(Item kind) {
        return data.weights().containsKey(kind) || Aquaculture.weights(kind) != null || Tide.weights(kind) != null
                || Starcatcher.weights(kind) != null;
    }

    public static Map<Item, Weights> all() {
        return data.weights();
    }

    /** The kinds the journal lists for the data: those a data file names, and the fish of the fishing table ({@link TableFish}). */
    public static Map<Item, Listing> listed() {
        return data.listed();
    }

    /** What the data was read from: a new object whenever it changed. */
    static Object version() {
        return data;
    }

    /** What the server sent: replaces the client's. */
    static void setClient(Map<Item, Weights> weights, Map<Item, Listing> listed) {
        data = new Data(Map.copyOf(weights), Map.copyOf(listed));
    }

    /** The server's loot tables are read: their fish join the listed ones, at their places where the data files state none. */
    static void readTables(MinecraftServer server) {
        list(TableFish.read(server));
    }

    private static void list(Map<Item, FishGuide.Habitat> tables) {
        Map<Item, Listing> listed = new HashMap<>();
        tables.forEach((kind, habitat) -> listed.put(kind, new Listing(habitat, "")));
        stated.forEach((kind, said) -> listed.put(kind, said.habitat() != null ? said
                : new Listing(tables.getOrDefault(kind, FishGuide.Habitat.ANY), said.place())));
        data = new Data(data.weights(), Map.copyOf(listed));
    }

    public static void onServerStarted(ServerStartedEvent event) {
        readTables(event.getServer());
    }

    public static void onAddReloadListener(AddReloadListenerEvent event) {
        event.addListener(new Loader());
    }

    private static final class Loader extends SimpleJsonResourceReloadListener {
        Loader() {
            super(GSON, FOLDER);
        }

        @Override
        protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
            Map<Item, Weights> read = new HashMap<>();
            Map<Item, Listing> places = new HashMap<>();
            files.forEach((id, json) -> {
                Item kind = ForgeRegistries.ITEMS.getValue(id);
                if (kind == null || !ForgeRegistries.ITEMS.containsKey(id)) {
                    // A fish of a mod that is not installed: its file waits unused.
                    return;
                }
                try {
                    var object = GsonHelper.convertToJsonObject(json, "fish");
                    double min = GsonHelper.getAsDouble(object, "min_weight");
                    double max = GsonHelper.getAsDouble(object, "max_weight");
                    if (min <= 0.0D || max < min) {
                        LOGGER.warn("Fish weights of {}: min_weight must be above 0 and at most max_weight", id);
                        return;
                    }
                    read.put(kind, new Weights(min, max));
                    String word = GsonHelper.getAsString(object, "habitat", "");
                    FishGuide.Habitat habitat = word.isEmpty() ? null : FishGuide.Habitat.byName(word);
                    if (habitat == null && !word.isEmpty()) {
                        LOGGER.warn("Fish weights of {}: no habitat is called \"{}\"", id, word);
                    }
                    places.put(kind, new Listing(habitat, GsonHelper.getAsString(object, "place", "")));
                } catch (RuntimeException e) {
                    LOGGER.warn("Fish weights of {} could not be read: {}", id, e.getMessage());
                }
            });
            stated = Map.copyOf(places);
            data = new Data(Map.copyOf(read), Map.of());
            // The fishing table's own fish join when every table is read ({@link #readTables}).
            list(Map.of());
        }
    }
}
