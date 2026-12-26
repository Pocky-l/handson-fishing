package com.pockyl.handson_fishing.gametest;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.angler.AnglerProgress;
import com.pockyl.handson_fishing.angler.FirstSteps;
import com.pockyl.handson_fishing.angler.Hints;
import com.pockyl.handson_fishing.compat.Aquaculture;
import com.pockyl.handson_fishing.look.RodMaterial;
import com.pockyl.handson_fishing.registry.FishingItems;
import com.pockyl.handson_fishing.rod.RodData;
import com.pockyl.handson_fishing.rod.RodTackle;
import com.pockyl.handson_fishing.station.RodSlots;
import com.pockyl.handson_fishing.tackle.AnglerLink;
import com.pockyl.handson_fishing.tackle.HandRules;
import com.pockyl.handson_fishing.tackle.TackleEntity;

import java.util.List;
import java.util.Optional;

import static com.pockyl.handson_fishing.gametest.FightTests.check;

/** The start: a first rod of wood and string casts on day one, the journal needs no fish, and each hint is told once. */
@GameTestHolder(HandsOnFishing.MOD_ID)
@PrefixGameTestTemplate(false)
public final class StartTests {
    /** What a first rod may be crafted of. */
    private static final List<TagKey<Item>> WOOD_AND_STRING = List.of(ItemTags.PLANKS, ItemTags.LOGS, Tags.Items.RODS_WOODEN,
            Tags.Items.STRINGS);

    private StartTests() {
    }

    /**
     * The blank, the wooden reel and the cork float are crafted from wood and string alone, the journal from a book and string;
     * string itself is the line (with Aquaculture its line too); a rod rigged with them casts.
     */
    @GameTest(template = "pool", timeoutTicks = 40)
    public static void woodAndStringRod(GameTestHelper helper) {
        woodAndString(helper, "handson_fishing:rod", FishingItems.ROD.get(), false);
        woodAndString(helper, "minecraft:fishing_rod", FishingItems.ROD.get(), false);
        woodAndString(helper, "handson_fishing:wooden_reel", FishingItems.WOODEN_REEL.get(), false);
        if (Aquaculture.loaded()) {
            woodAndString(helper, "aquaculture:fishing_line", Anglers.item("aquaculture", "fishing_line"), false);
        }
        woodAndString(helper, "handson_fishing:cork_float", FishingItems.CORK_FLOAT.get(), false);
        woodAndString(helper, "handson_fishing:angler_journal", FishingItems.JOURNAL.get(), true);
        Anglers.pour(helper);
        Player player = Anglers.onBank(helper, false);
        ItemStack rod = new ItemStack(FishingItems.ROD.get());
        RodData.setReel(rod, new ItemStack(FishingItems.WOODEN_REEL.get()));
        RodTackle.slots(rod).setStackInSlot(RodSlots.LINE, new ItemStack(Items.STRING));
        RodTackle.slots(rod).setStackInSlot(RodSlots.BOBBER, new ItemStack(FishingItems.CORK_FLOAT.get()));
        player.setItemInHand(InteractionHand.MAIN_HAND, rod);
        InteractionResultHolder<ItemStack> cast = rod.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        TackleEntity tackle = AnglerLink.of(player);
        check(helper, cast.getResult().consumesAction() && tackle != null, "a rod of wood and string casts: " + cast.getResult());
        tackle.discard();
        helper.succeed();
    }

    /** The first rod blank in the bag, crafted or found, brings the journal once; the hint says where it went. */
    @GameTest(template = "pool", timeoutTicks = 40)
    public static void journalWithFirstRod(GameTestHelper helper) {
        ServerPlayer player = (ServerPlayer) Anglers.onBank(helper, true);
        player.getInventory().add(new ItemStack(FishingItems.ROD.get()));
        player.inventoryMenu.broadcastChanges();
        check(helper, journals(player) == 1, "the first blank brings one journal: " + journals(player));
        check(helper, AnglerProgress.of(player).owes(Hints.JOURNAL), "the journal's hint waits to be shown");
        check(helper, AnglerProgress.of(player).did(FirstSteps.BLANK), "the first chapter's step is done with the blank in hand");
        player.getInventory().add(new ItemStack(FishingItems.ROD.get()));
        player.inventoryMenu.broadcastChanges();
        check(helper, journals(player) == 1, "a second blank brings no second journal: " + journals(player));
        helper.getLevel().getServer().getPlayerList().remove(player);
        helper.succeed();
    }

    private static int journals(Player player) {
        return player.getInventory().countItem(FishingItems.JOURNAL.get());
    }

    private static void woodAndString(GameTestHelper helper, String recipe, Item result, boolean book) {
        Optional<? extends Recipe<?>> found = helper.getLevel().getRecipeManager().byKey(ResourceLocation.tryParse(recipe)).map(holder -> holder.value());
        check(helper, found.isPresent() && found.get().getResultItem(helper.getLevel().registryAccess()).is(result), "no recipe " + recipe);
        for (Ingredient ingredient : found.get().getIngredients()) {
            for (ItemStack option : ingredient.getItems()) {
                boolean allowed = book && option.is(Items.BOOK) || WOOD_AND_STRING.stream().anyMatch(option::is);
                check(helper, allowed, recipe + " needs " + option.getItem() + ", not wood or string");
            }
        }
    }

    /** The first fish hooked by the button tells how to reel, once; junk says nothing, nor does a rod in tracked hands. */
    @GameTest(template = "pool", timeoutTicks = 40, batch = "reel_hint")
    public static void reelHintWithTheFirstFish(GameTestHelper helper) {
        Anglers.Out angler = Anglers.out(helper, RodMaterial.NEPTUNIUM, true, true);
        ServerPlayer player = (ServerPlayer) angler.player();
        angler.tackle().onLine().hook(List.of(new ItemStack(Items.STICK)), angler.rod());
        check(helper, !AnglerProgress.of(player).did("hint_" + Hints.REEL), "junk teaches no reeling");
        angler.tackle().onLine().hook(List.of(new ItemStack(Items.COD)), angler.rod());
        check(helper, AnglerProgress.of(player).did("hint_" + Hints.REEL), "the first fish tells how to reel");
        check(helper, !Hints.tell(player, Hints.REEL), "and it is told once");
        angler.leave(helper);

        Anglers.Out hands = Anglers.out(helper, RodMaterial.NEPTUNIUM, true, true);
        ServerPlayer tracked = (ServerPlayer) hands.player();
        check(helper, HandRules.work(tracked, 0.0F, 1.0F, false, Anglers.TIP), "the hands work the rod");
        hands.tackle().onLine().hook(List.of(new ItemStack(Items.COD)), hands.rod());
        check(helper, !AnglerProgress.of(tracked).did("hint_" + Hints.REEL), "tracked hands have hints of their own");
        hands.leave(helper);
        helper.succeed();
    }

    /** A hint is told the first time only, and the first cast is written in the journal's first goal. */
    @GameTest(template = "pool", timeoutTicks = 40)
    public static void hintsOnce(GameTestHelper helper) {
        ServerPlayer player = (ServerPlayer) Anglers.onBank(helper, true);
        check(helper, Hints.tell(player, Hints.MISSED) && !Hints.tell(player, Hints.MISSED), "the missed bite is told once");
        check(helper, Hints.tell(player, Hints.LANDED, Hints.AFTER_CATCH) && !Hints.tell(player, Hints.LANDED),
                "a hint told later counts as told");
        AnglerProgress progress = AnglerProgress.of(player);
        check(helper, !progress.did(FirstSteps.CAST), "no cast yet");
        FirstSteps.cast(player);
        check(helper, AnglerProgress.of(player).did(FirstSteps.CAST), "the first cast is marked");
        helper.getLevel().getServer().getPlayerList().remove(player);
        helper.succeed();
    }
}
