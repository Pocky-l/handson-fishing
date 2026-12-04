package com.pockyl.handson_fishing.angler;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.mojang.logging.LogUtils;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import com.pockyl.handson_fishing.compat.Aquaculture;
import com.pockyl.handson_fishing.compat.Starcatcher;
import com.pockyl.handson_fishing.compat.Tide;

import java.util.HashMap;
import java.util.Map;

/**
 * How heavy each kind of fish grows. Data first: {@code data/<namespace>/handson_fishing/fish/<item>.json} names the item
 * {@code <namespace>:<item>} and gives {@code min_weight} and {@code max_weight} in pounds (ours ship for vanilla's fish; a
 * pack adds any mod's). Then Aquaculture's own weights, when it is installed, then Tide's and Starcatcher's sizes as weights. Any
 * other fish of {@code #minecraft:fishes} gets {@link #DEFAULT}. The server sends its data to each player, so a fish is drawn at the same size on every screen.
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

    /** The lightest a fish is weighed at, pounds: weights are kept to a hundredth (vanilla's tropical fish's smallest). */
    public static final double LIGHTEST = 0.01D;
    /** A fish nothing says the weight of: a middling fish. */
    public static final Weights DEFAULT = new Weights(0.5D, 12.0D);
    private static final String FOLDER = "handson_fishing/fish";
    private static final Gson GSON = new GsonBuilder().create();
    private static final Logger LOGGER = LogUtils.getLogger();

    /** The data packs' weights: the server's own, or what the server sent this client. */
    private static volatile Map<Item, Weights> data = Map.of();

    private FishTraits() {
    }

    /** The weights of a kind of fish; null for what is no fish. */
    @Nullable
    public static Weights of(Item kind) {
        Weights weights = data.get(kind);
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
        return new ItemStack(kind).is(ItemTags.FISHES) ? DEFAULT : null;
    }

    /** Whether data, Aquaculture, Tide or Starcatcher says this kind's weights (not only the default of a fish). */
    public static boolean known(Item kind) {
        return data.containsKey(kind) || Aquaculture.weights(kind) != null || Tide.weights(kind) != null
                || Starcatcher.weights(kind) != null;
    }

    public static Map<Item, Weights> all() {
        return data;
    }

    /** The weights the server sent: replace the client's. */
    static void setClient(Map<Item, Weights> weights) {
        data = Map.copyOf(weights);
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
                } catch (RuntimeException e) {
                    LOGGER.warn("Fish weights of {} could not be read: {}", id, e.getMessage());
                }
            });
            data = Map.copyOf(read);
        }
    }
}
