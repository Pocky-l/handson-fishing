package com.pockyl.handson_fishing.gametest;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.fml.ModList;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.angler.FishGuide;
import com.pockyl.handson_fishing.angler.FishTraits;

import java.util.ArrayList;
import java.util.List;

import static com.pockyl.handson_fishing.gametest.FightTests.check;

/**
 * Fish of mods and data packs we do not know by name: weighed, and in the journal. In every run; the kinds of the mods that only add
 * fish are looked at where those are installed ({@code runGameTestServerFishes}).
 */
public final class OtherFishTests {
    private static final String FOLDER = "handson_fishing/fish";

    private OtherFishTests() {
    }

    /** Each of our data files for a mod that is here names an item that mod has. */
    @GameTest(template = "empty", batch = "other_fish")
    public static void fishFilesNameRealFish(GameTestHelper helper) {
        List<Identifier> wrong = new ArrayList<>();
        int read = 0;
        for (Identifier file : helper.getLevel().getServer().getResourceManager()
                .listResources(FOLDER, path -> path.getPath().endsWith(".json")).keySet()) {
            if (!ModList.get().isLoaded(file.getNamespace())) {
                continue;
            }
            Identifier item = file.withPath(file.getPath().substring(FOLDER.length() + 1, file.getPath().length() - ".json".length()));
            read++;
            if (BuiltInRegistries.ITEM.getOptional(item).filter(kind -> FishTraits.all().containsKey(kind)).isEmpty()) {
                wrong.add(item);
            }
        }
        check(helper, read >= 4 && wrong.isEmpty(), read + " files, these name nothing: " + wrong);
        helper.succeed();
    }

    /** A fish nobody wrote down is weighed by its creature's body: a salmon heavier than a cod, a tropical fish lighter. */
    @GameTest(template = "empty", batch = "other_fish")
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
    @GameTest(template = "empty", batch = "other_fish")
    public static void fishOfTheTableAreInTheBook(GameTestHelper helper) {
        FishTraits.listed().keySet().forEach(kind -> check(helper, FishGuide.listed(kind), kind + " is in the book"));
        helper.succeed();
    }
}
