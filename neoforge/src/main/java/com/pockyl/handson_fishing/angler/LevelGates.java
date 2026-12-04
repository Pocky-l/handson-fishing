package com.pockyl.handson_fishing.angler;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.Item;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.compat.Starcatcher;
import com.pockyl.handson_fishing.compat.Tide;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What a level wants of the journal besides experience: kinds caught (shares of vanilla's and Aquaculture's kinds this pack has,
 * so a pack without some is never shut out), the places they live, kinds caught at three and four stars, giants and a long one.
 * Every other fish caught (Tide's, Starcatcher's, a data pack's) counts too, at its own place when that place is wanted, else as
 * one of any water; the wants stay measured by vanilla's and Aquaculture's kinds. Experience past a mark waits at its gate; the
 * journal says what is missing.
 */
public final class LevelGates {
    /** For each level from 1: the share of vanilla's and Aquaculture's kinds caught. 37 kinds: 2, 4, 7, 10, 14, 18, 22, 26, 31. */
    private static final double[] KINDS = {0.0D, 0.054D, 0.108D, 0.19D, 0.27D, 0.38D, 0.49D, 0.6D, 0.7D, 0.85D};
    /** Places with a kind caught; at the top level every place there is. */
    private static final int[] HABITATS = {0, 1, 1, 2, 3, 4, 5, 6, 7, Integer.MAX_VALUE};
    private static final int[] THREE_STAR_KINDS = {0, 0, 0, 0, 0, 0, 3, 0, 0, 0};
    private static final int[] FOUR_STAR_KINDS = {0, 0, 0, 0, 0, 0, 0, 5, 8, 12};
    private static final int[] GIANTS = {0, 0, 0, 0, 0, 0, 0, 0, 1, 3};
    /** The top level wants one giant this long, blocks. */
    public static final double TOP_GIANT_LENGTH = 2.5D;

    private LevelGates() {
    }

    /** One thing a level still wants: what (its lang key's end), how many more, and for places their names. */
    public record Need(String what, int more, List<FishGuide.Habitat> habitats) {
    }

    /** What the journal still lacks for {@code level}, by this pack's vanilla and Aquaculture kinds; empty when its gate is open. */
    public static List<Need> missing(AnglerProgress progress, int level) {
        return missing(progress, level, FishGuide.gateKinds());
    }

    /** {@link #missing} against a given list of kinds (the tests: a pack without some of them). */
    public static List<Need> missing(AnglerProgress progress, int level, List<Item> kinds) {
        List<Need> needs = new ArrayList<>();
        if (level <= 1 || level > AnglerProgress.MAX_LEVEL) {
            return needs;
        }
        int at = level - 1;
        int caught = 0;
        int threeStars = 0;
        int fourStars = 0;
        Set<FishGuide.Habitat> places = EnumSet.noneOf(FishGuide.Habitat.class);
        Set<FishGuide.Habitat> fished = EnumSet.noneOf(FishGuide.Habitat.class);
        for (Item kind : kinds) {
            places.add(FishGuide.habitat(kind));
            AnglerProgress.Record record = progress.record(kind);
            if (record == null) {
                continue;
            }
            caught++;
            fished.add(FishGuide.habitat(kind));
            threeStars += record.stars() >= 3 ? 1 : 0;
            fourStars += record.stars() >= 4 ? 1 : 0;
        }
        // Other mods' fish count here too: with Tide or Starcatcher most catches are theirs, and Tide leaves vanilla's four fish to
        // warm water. Each is one more kind caught, at its place when that place is wanted (else any water), with its stars; the wants
        // stay measured by vanilla's and Aquaculture's kinds, so a pack of a hundred more fish asks no more of the angler.
        Map<Item, FishGuide.Entry> book = FishGuide.entries();
        for (Item kind : progress.caughtKinds()) {
            AnglerProgress.Record record = progress.record(kind);
            if (record == null || kinds.contains(kind) || FishGuide.gateKind(kind) || !book.containsKey(kind) && !otherModsFish(kind)) {
                continue;
            }
            caught++;
            FishGuide.Entry entry = book.get(kind);
            FishGuide.Habitat place = entry == null ? FishGuide.Habitat.ANY : entry.habitat();
            if (places.contains(place)) {
                fished.add(place);
            } else if (places.contains(FishGuide.Habitat.ANY)) {
                fished.add(FishGuide.Habitat.ANY);
            }
            threeStars += record.stars() >= 3 ? 1 : 0;
            fourStars += record.stars() >= 4 ? 1 : 0;
        }
        need(needs, "kinds", (int) Math.round(KINDS[at] * kinds.size()), caught);
        int wantPlaces = Math.min(HABITATS[at], places.size());
        if (fished.size() < wantPlaces) {
            List<FishGuide.Habitat> unfished = new ArrayList<>(places);
            unfished.removeAll(fished);
            needs.add(new Need("habitats", wantPlaces - fished.size(), unfished));
        }
        need(needs, "three_stars", Math.min(THREE_STAR_KINDS[at], kinds.size()), threeStars);
        need(needs, "four_stars", Math.min(FOUR_STAR_KINDS[at], kinds.size()), fourStars);
        need(needs, "giants", GIANTS[at], progress.giants());
        if (level == AnglerProgress.MAX_LEVEL && progress.longestGiant() < TOP_GIANT_LENGTH) {
            needs.add(new Need("long_giant", 1, List.of()));
        }
        return needs;
    }

    /** What a level still wants, as the journal and the chat say it. */
    public static Component text(Need need) {
        String key = "journal." + HandsOnFishing.MOD_ID + ".needs." + need.what();
        if (need.what().equals("habitats")) {
            MutableComponent places = Component.empty();
            for (int i = 0; i < need.habitats().size(); i++) {
                places.append(i == 0 ? Component.empty() : Component.literal(", "))
                        .append(Component.translatable(need.habitats().get(i).key()));
            }
            return Component.translatable(key, places);
        }
        if (need.what().equals("long_giant")) {
            return Component.translatable(key, String.format(java.util.Locale.ROOT, "%.1f", TOP_GIANT_LENGTH));
        }
        return Component.translatable(key, need.more());
    }

    /** A fish of Tide's or Starcatcher's (they know its sizes) that the journal does not list, such as one of lava. */
    private static boolean otherModsFish(Item kind) {
        return Tide.weights(kind) != null || Starcatcher.weights(kind) != null;
    }

    private static void need(List<Need> needs, String what, int want, int have) {
        if (have < want) {
            needs.add(new Need(what, want - have, List.of()));
        }
    }
}
