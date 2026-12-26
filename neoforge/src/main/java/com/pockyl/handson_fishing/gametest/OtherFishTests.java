package com.pockyl.handson_fishing.gametest;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.angler.FishGuide;
import com.pockyl.handson_fishing.angler.FishTraits;
import com.pockyl.handson_fishing.tackle.LiveFish;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static com.pockyl.handson_fishing.gametest.FightTests.check;

/**
 * Fish of mods and data packs we do not know by name: weighed, and in the journal. In every run; the kinds of the mods that only add
 * fish are looked at where those are installed ({@code runGameTestServerFishes}).
 */
@PrefixGameTestTemplate(false)
public final class OtherFishTests {
    private static final String FOLDER = "handson_fishing/fish";

    private OtherFishTests() {
    }

    public static void register(RegisterGameTestsEvent event) {
        event.register(OtherFishTests.class);
    }

    /** Each of our data files for a mod that is here names an item that mod has. */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "empty", batch = "otherFish")
    public static void fishFilesNameRealFish(GameTestHelper helper) {
        List<ResourceLocation> wrong = new ArrayList<>();
        int read = 0;
        for (ResourceLocation file : helper.getLevel().getServer().getResourceManager()
                .listResources(FOLDER, path -> path.getPath().endsWith(".json")).keySet()) {
            if (!ModList.get().isLoaded(file.getNamespace())) {
                continue;
            }
            ResourceLocation item = file.withPath(file.getPath().substring(FOLDER.length() + 1, file.getPath().length() - ".json".length()));
            read++;
            if (BuiltInRegistries.ITEM.getOptional(item).filter(kind -> FishTraits.all().containsKey(kind)).isEmpty()) {
                wrong.add(item);
            }
        }
        check(helper, read >= 4 && wrong.isEmpty(), read + " files, these name nothing: " + wrong);
        helper.succeed();
    }

    /** A fish nobody wrote down is weighed by its creature's body: a salmon heavier than a cod, a tropical fish lighter. */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "empty", batch = "otherFish")
    public static void unknownFishWeighByTheirBody(GameTestHelper helper) {
        double cod = FishTraits.bySize(Items.COD).max();
        check(helper, Math.abs(cod - FishTraits.DEFAULT.max()) < 0.01D, "a cod's body weighs the middling fish: " + cod);
        check(helper, FishTraits.bySize(Items.SALMON).max() > cod * 1.5D, "a salmon more: " + FishTraits.bySize(Items.SALMON));
        check(helper, FishTraits.bySize(Items.STICK).equals(FishTraits.DEFAULT), "no creature: the middling fish");
        BuiltInRegistries.ITEM.stream().filter(kind -> new ItemStack(kind).is(ItemTags.FISHES)).forEach(kind -> {
            FishTraits.Weights weights = FishTraits.of(kind);
            check(helper, weights != null && weights.min() > 0.0D && weights.max() > weights.min(),
                    kind + " has a sensible weight: " + weights);
        });
        helper.succeed();
    }

    /** The fish of the fishing table are listed, with no file for them needed. */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "empty", batch = "otherFish")
    public static void fishOfTheTableAreInTheBook(GameTestHelper helper) {
        FishTraits.listed().keySet().forEach(kind -> check(helper, FishGuide.listed(kind), kind + " is in the book"));
        // Upgrade Aquatic puts its three into vanilla's table, each in its biomes.
        for (Map.Entry<String, FishGuide.Habitat> fish : Map.of("upgrade_aquatic:perch", FishGuide.Habitat.SWAMP,
                "upgrade_aquatic:lionfish", FishGuide.Habitat.SEA).entrySet()) {
            BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(fish.getKey())).ifPresent(kind ->
                    check(helper, FishGuide.habitat(kind) == fish.getValue(), fish.getKey() + " lives in " + FishGuide.habitat(kind)));
        }
        helper.succeed();
    }

    /** Unusual Fish's raw fish are its living ones, and the journal says what brings them. */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "empty", batch = "otherFish")
    public static void rawFishAreTheirLivingOnes(GameTestHelper helper) {
        int living = 0;
        for (Item kind : FishTraits.listed().keySet()) {
            ResourceLocation id = BuiltInRegistries.ITEM.getKey(kind);
            if (!id.getNamespace().equals("unusualfishmod")) {
                continue;
            }
            check(helper, FishGuide.entry(kind).places().contains("enchantment.unusualfishmod.unusual_catch"), id + " says its enchantment");
            EntityType<?> type = LiveFish.typeOf(kind).orElse(null);
            if (type != null) {
                living++;
                check(helper, LiveFish.itemOf(type.create(helper.getLevel())).is(kind), id + " is what its creature lands as");
            }
        }
        check(helper, !ModList.get().isLoaded("unusualfishmod") || living >= 5, "living kinds of Unusual Fish: " + living);
        helper.succeed();
    }
}
