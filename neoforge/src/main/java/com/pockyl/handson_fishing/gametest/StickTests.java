package com.pockyl.handson_fishing.gametest;

import com.pockyl.handson_fishing.rod.RodTackle;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Unit;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.VillagerTrade;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.CommonHooks;

import com.pockyl.diegesis.api.state.SlotStorage;
import com.pockyl.handson_fishing.compat.Aquaculture;
import com.pockyl.handson_fishing.look.RodMaterial;
import com.pockyl.handson_fishing.registry.FishingItems;
import com.pockyl.handson_fishing.rod.BlankMaterials;
import com.pockyl.handson_fishing.rod.RodData;
import com.pockyl.handson_fishing.rod.RodParts;
import com.pockyl.handson_fishing.station.RodSlots;
import com.pockyl.handson_fishing.tackle.AnglerLink;
import com.pockyl.handson_fishing.tackle.Cast;
import com.pockyl.handson_fishing.tackle.TackleEntity;
import com.pockyl.handson_fishing.tackle.TackleState;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** The rod built by hand, as a server can check it: its recipes, the materials installed on it, casting, and the retired rods. */
final class StickTests {
    private StickTests() {
    }

    /**
     * Only the stick is crafted: our rod and reel have recipes, vanilla's rod shape makes our blank, the retired rods none, and carrot (and warped fungus) on a stick
     * is made of what our blank is made of (never of a rod, which would lose its parts) as well as of vanilla's rod.
     */
    static void recipes(GameTestHelper helper) {
        RecipeManager recipes = Anglers.recipes(helper);
        Optional<? extends Recipe<?>> rod = Anglers.recipe(helper, id("handson_fishing", "rod"));
        check(helper, rod.isPresent() && Anglers.result(helper, rod.get()).is(FishingItems.ROD.get()),
                "the rod blank is crafted");
        check(helper, Anglers.recipe(helper, id("handson_fishing", "wooden_reel")).isPresent(), "the wooden reel is crafted");
        Optional<? extends Recipe<?>> vanillaShape = Anglers.recipe(helper, id("minecraft", "fishing_rod"));
        check(helper, vanillaShape.isPresent() && Anglers.result(helper, vanillaShape.get()).is(FishingItems.ROD.get()),
                "vanilla's rod shape makes the rod blank");
        for (String retired : new String[] {"aquaculture:iron_fishing_rod", "aquaculture:golden_fishing_rod",
                "aquaculture:diamond_fishing_rod", "aquaculture:neptunium_fishing_rod"}) {
            check(helper, Anglers.recipe(helper, Identifier.tryParse(retired)).isEmpty(), "no recipe left for " + retired);
        }
        for (net.minecraft.world.item.crafting.RecipeHolder<?> holder : recipes.getRecipes()) {
            if (holder.value() instanceof CraftingRecipe crafting) {
                Item made = Anglers.result(helper, crafting).getItem();
                check(helper, RodMaterial.of(made) == null, "a recipe still makes a retired rod: " + holder.id());
            }
        }
        for (String bait : new String[] {"carrot", "warped_fungus"}) {
            Optional<? extends Recipe<?>> ours = Anglers.recipe(helper, id("handson_fishing", bait + "_on_a_stick"));
            check(helper, ours.isPresent() && Anglers.ingredients(ours.get()).stream()
                    .noneMatch(ingredient -> ingredient.test(new ItemStack(FishingItems.ROD.get()))), bait + " on a stick eats our rod and its parts");
            Item baitItem = bait.equals("carrot") ? Items.CARROT : Items.WARPED_FUNGUS;
            Item onAStick = bait.equals("carrot") ? Items.CARROT_ON_A_STICK : Items.WARPED_FUNGUS_ON_A_STICK;
            CraftingInput sticks = grid(new ItemStack(Items.STICK), new ItemStack(Items.STICK), new ItemStack(Items.STICK),
                    new ItemStack(Items.STRING), new ItemStack(baitItem));
            check(helper, recipe(helper, sticks).map(found -> found.assemble(sticks).is(onAStick)).orElse(false),
                    bait + " on a stick is not made of the blank's sticks, string and the bait");
            Optional<? extends Recipe<?>> vanilla = Anglers.recipe(helper, id("minecraft", bait + "_on_a_stick"));
            check(helper, vanilla.isPresent() && Anglers.ingredients(vanilla.get()).stream()
                    .anyMatch(ingredient -> ingredient.test(new ItemStack(Items.FISHING_ROD))), bait + " on a stick still takes vanilla's rod");
        }
        helper.succeed();
    }

    /**
     * Three of a material install it; the blank is new, its uses, enchantability and repair follow, its enchantments stay. A lesser
     * material installs nothing.
     */
    static void installMaterial(GameTestHelper helper) {
        ItemStack rod = new ItemStack(FishingItems.ROD.get());
        check(helper, RodData.material(rod) == RodMaterial.WOODEN && rod.getMaxDamage() == 64, "a crafted blank is wooden, 64 uses");
        check(helper, name(rod).equals("item.handson_fishing.rod.blank.wooden"), "a bare blank is named a blank: " + name(rod));
        rod.enchant(Anglers.enchantment(helper, Enchantments.LUCK_OF_THE_SEA), 1);
        rod.setDamageValue(40);
        ItemStack two = new ItemStack(Items.IRON_INGOT, 2);
        check(helper, !BlankMaterials.install(rod, two) && two.getCount() == 2, "two ingots are too few and nothing is taken");
        check(helper, !BlankMaterials.install(rod, new ItemStack(Items.STICK, 64)), "a stick installs nothing");
        Player player = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        ItemStack ten = new ItemStack(Items.IRON_INGOT, 10);
        player.getInventory().setItem(5, new ItemStack(Items.GOLD_INGOT, 20));
        check(helper, BlankMaterials.paidWith(player, two) == two, "with no other stack a piece of two pays nothing more");
        player.getInventory().setItem(6, ten);
        check(helper, BlankMaterials.paidWith(player, two) == ten && BlankMaterials.paidWith(player, ten) == ten,
                "a hand's piece of a stack of two is paid from the stack of ten");
        ItemStack iron = new ItemStack(Items.IRON_INGOT, 5);
        check(helper, BlankMaterials.install(rod, iron) && iron.getCount() == 2, "three iron ingots install iron and are taken");
        check(helper, RodData.material(rod) == RodMaterial.IRON && rod.getMaxDamage() == 125 && rod.getDamageValue() == 0,
                "an iron blank: 125 uses, unworn: " + rod.getDamageValue() + "/" + rod.getMaxDamage());
        var enchantable = rod.get(net.minecraft.core.component.DataComponents.ENCHANTABLE);
        var repairable = rod.get(net.minecraft.core.component.DataComponents.REPAIRABLE);
        check(helper, enchantable != null && enchantable.value() == 14 && repairable != null
                && repairable.isValidRepairItem(new ItemStack(Items.IRON_INGOT)) && !repairable.isValidRepairItem(new ItemStack(Items.OAK_PLANKS)),
                "iron's enchantability and repair");
        check(helper, rod.getEnchantmentLevel(Anglers.enchantment(helper, Enchantments.LUCK_OF_THE_SEA)) == 1, "the enchantment stays");
        check(helper, !BlankMaterials.install(rod, new ItemStack(Items.IRON_INGOT, 3)), "the same material again installs nothing");
        // The best material there is: Aquaculture's neptunium, else diamond.
        RodMaterial best = Aquaculture.loaded() ? RodMaterial.NEPTUNIUM : RodMaterial.DIAMOND;
        ItemStack ingots = Aquaculture.loaded() ? new ItemStack(Anglers.item("aquaculture", "neptunium_ingot"), 3) : new ItemStack(Items.DIAMOND, 3);
        check(helper, BlankMaterials.install(rod, ingots) && RodData.material(rod) == best && rod.getMaxDamage() == BlankMaterials.uses(best),
                best + " installs");
        RodParts parts = RodParts.of(rod);
        check(helper, parts != null && parts.material() == best && parts.reel() == null && !parts.line(),
                "the look follows: the new blank, no reel, no line: " + parts);
        ItemStack lesser = new ItemStack(Items.GOLD_INGOT, 3);
        check(helper, !BlankMaterials.install(rod, lesser) && lesser.getCount() == 3 && RodData.material(rod) == best,
                "a lesser material never replaces a better one");
        helper.succeed();
    }

    /**
     * A stronger blank at a crafting table, by the rules of the hands: the rod and three of a material, the rod's parts and
     * enchantments kept and its wear gone; never the same or a lesser material, nothing else in the grid. Shapeless recipes
     * that fit the inventory's grid, so the recipe viewers show them; neptunium only with Aquaculture.
     */
    static void craftBlank(GameTestHelper helper) {
        ItemStack rod = new ItemStack(FishingItems.ROD.get());
        RodData.setReel(rod, new ItemStack(FishingItems.WOODEN_REEL.get()));
        RodTackle.slots(rod).setStackInSlot(RodTackle.LINE, new ItemStack(FishingItems.SILK_LINE.get()));
        rod.enchant(Anglers.enchantment(helper, Enchantments.LUCK_OF_THE_SEA), 1);
        rod.setDamageValue(20);
        ItemStack iron = crafted(helper, rod, Items.IRON_INGOT, Items.IRON_INGOT, Items.IRON_INGOT);
        check(helper, RodData.material(iron) == RodMaterial.IRON && iron.getDamageValue() == 0 && iron.getCount() == 1,
                "three iron ingots make an unworn iron blank: " + iron.getComponents());
        check(helper, !RodData.reel(iron).isEmpty() && RodData.hasLine(iron)
                && iron.getEnchantmentLevel(Anglers.enchantment(helper, Enchantments.LUCK_OF_THE_SEA)) == 1,
                "the reel, the line and the enchantment stay");
        check(helper, RodData.material(rod) == RodMaterial.WOODEN, "the rod in the grid is not changed");
        check(helper, crafted(helper, rod, Items.IRON_INGOT, Items.IRON_INGOT).isEmpty(), "two ingots are too few");
        check(helper, crafted(helper, rod, Items.IRON_INGOT, Items.IRON_INGOT, Items.IRON_INGOT, Items.STICK).isEmpty(),
                "nothing else may lie in the grid");
        check(helper, crafted(helper, rod, Items.IRON_INGOT, Items.GOLD_INGOT, Items.DIAMOND).isEmpty(), "one material at a time");
        check(helper, crafted(helper, iron, Items.IRON_INGOT, Items.IRON_INGOT, Items.IRON_INGOT).isEmpty(), "not the same material");
        check(helper, RodData.material(crafted(helper, iron, Items.GOLD_INGOT, Items.GOLD_INGOT, Items.GOLD_INGOT)) == RodMaterial.GOLD,
                "iron to gold, sideways");
        ItemStack diamond = crafted(helper, iron, Items.DIAMOND, Items.DIAMOND, Items.DIAMOND);
        check(helper, RodData.material(diamond) == RodMaterial.DIAMOND, "iron to diamond");
        check(helper, crafted(helper, diamond, Items.GOLD_INGOT, Items.GOLD_INGOT, Items.GOLD_INGOT).isEmpty(), "never a lesser material");
        CraftingInput two = grid(rod.copy(), rod.copy(), new ItemStack(Items.IRON_INGOT), new ItemStack(Items.IRON_INGOT),
                new ItemStack(Items.IRON_INGOT));
        check(helper, recipe(helper, two).isEmpty(), "two rods at once make nothing");
        for (String material : new String[] {"iron", "gold", "diamond", "neptunium"}) {
            Optional<? extends Recipe<?>> blank = Anglers.recipe(helper, id("handson_fishing", material + "_blank"));
            boolean wanted = !material.equals("neptunium") || Aquaculture.loaded();
            check(helper, blank.isPresent() == wanted, material + " blank recipe " + (wanted ? "missing" : "without Aquaculture"));
            check(helper, blank.isEmpty() || blank.get() instanceof ShapelessRecipe shapeless && !shapeless.isSpecial()
                    && !shapeless.placementInfo().isImpossibleToPlace() && shapeless.placementInfo().ingredients().size() <= 4,
                    material + " blank recipe is not shown as a shapeless one");
        }
        helper.succeed();
    }

    /** What a crafting grid holding the rod and these items makes; empty when no recipe takes them. */
    private static ItemStack crafted(GameTestHelper helper, ItemStack rod, Item... items) {
        ItemStack[] stacks = new ItemStack[items.length + 1];
        stacks[0] = rod;
        for (int i = 0; i < items.length; i++) {
            stacks[i + 1] = new ItemStack(items[i]);
        }
        CraftingInput grid = grid(stacks);
        return recipe(helper, grid).map(found -> found.assemble(grid)).orElse(ItemStack.EMPTY);
    }

    private static Optional<CraftingRecipe> recipe(GameTestHelper helper, CraftingInput grid) {
        return Anglers.recipes(helper).getRecipeFor(RecipeType.CRAFTING, grid, helper.getLevel()).map(holder -> holder.value());
    }

    private static CraftingInput grid(ItemStack... stacks) {
        List<ItemStack> items = new ArrayList<>();
        for (int slot = 0; slot < 9; slot++) {
            items.add(slot < stacks.length ? stacks[slot] : ItemStack.EMPTY);
        }
        return CraftingInput.of(3, 3, items);
    }

    /**
     * A blank casts nothing; with a line it casts the mod's tackle (never vanilla's hook) and is named a fishing rod. Without a
     * reel the line is tied to the tip and the cast goes {@link TackleEntity#POLE_CAST} as far.
     */
    static void castNeedsReelAndLine(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        player.snapTo(helper.absoluteVec(new Vec3(1.5D, 2.0D, 1.5D)));
        ItemStack rod = new ItemStack(FishingItems.ROD.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, rod);
        rod.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        check(helper, !AnglerLink.fishing(player), "a bare blank does not cast");
        check(helper, RodData.missing(rod) != null && key(RodData.missing(rod)).endsWith("no_line"), "it lacks the line");
        RodData.setReel(rod, new ItemStack(FishingItems.WOODEN_REEL.get()));
        rod.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        check(helper, !AnglerLink.fishing(player), "a reel without line does not cast");
        RodTackle.slots(rod).setStackInSlot(2, new ItemStack(Items.STRING));
        check(helper, RodData.missing(rod) == null && name(rod).equals("item.handson_fishing.rod.rigged.wooden"),
                "with a reel and a line it is a fishing rod: " + name(rod));
        rod.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        TackleEntity cast = AnglerLink.of(player);
        check(helper, cast != null && player.fishing == null, "it casts the mod's tackle, not vanilla's hook: " + player.fishing);
        double withReel = cast != null ? cast.castScale() : 0.0;
        if (cast != null) {
            cast.discard();
        }
        RodData.setReel(rod, ItemStack.EMPTY);
        check(helper, RodData.missing(rod) == null, "a line tied to the tip is enough");
        rod.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        TackleEntity poled = AnglerLink.of(player);
        check(helper, poled != null, "a rod without a reel casts too");
        double pole = poled != null ? poled.castScale() : 0.0;
        check(helper, pole > 0.0 && pole < withReel * 0.8, "but shorter: " + pole + " against " + withReel);
        if (poled != null) {
            poled.discard();
        }
        helper.succeed();
    }

    /** Without a float nothing holds the hook up: in a column of water it sinks to the bottom (and nothing bites there). */
    static void bareHookSinks(GameTestHelper helper) {
        for (int y = 1; y <= 4; y++) {
            helper.setBlock(1, y, 1, net.minecraft.world.level.block.Blocks.WATER);
            helper.setBlock(0, y, 1, net.minecraft.world.level.block.Blocks.GLASS);
            helper.setBlock(2, y, 1, net.minecraft.world.level.block.Blocks.GLASS);
            helper.setBlock(1, y, 0, net.minecraft.world.level.block.Blocks.GLASS);
            helper.setBlock(1, y, 2, net.minecraft.world.level.block.Blocks.GLASS);
        }
        helper.setBlock(1, 0, 1, net.minecraft.world.level.block.Blocks.STONE);
        Player player = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        player.snapTo(helper.absoluteVec(new Vec3(1.5D, 6.0D, 0.5D)));
        ItemStack rod = new ItemStack(FishingItems.ROD.get());
        // On a reel, so the line runs out as the hook sinks: a pole's line is only Cast.POLE_LINE long.
        RodData.setReel(rod, new ItemStack(FishingItems.WOODEN_REEL.get()));
        ItemStack line = new ItemStack(Items.STRING);
        RodTackle.slots(rod).setStackInSlot(RodSlots.LINE, line.copy());
        player.setItemInHand(InteractionHand.MAIN_HAND, rod);
        Vec3 top = helper.absoluteVec(new Vec3(1.5D, 4.7D, 1.5D));
        TackleEntity hook = TackleEntity.placed(player, rod, top, TackleState.SINK);
        helper.runAfterDelay(80, () -> {
            double sunk = top.y - hook.getY();
            check(helper, !hook.floats() && hook.state() == TackleState.SINK && sunk > 2.5, "the bare hook went down " + sunk
                    + " blocks");
            hook.discard();
            helper.succeed();
        });
    }

    /**
     * The held scene's slots: what goes on needs what it goes on (hook and bobber the line, bait the hook; a line any rod), the
     * reel seat takes reels only, and what is put in lands in the rod's tackle slots.
     */
    static void sceneSlots(GameTestHelper helper) {
        ItemStack rod = new ItemStack(FishingItems.ROD.get());
        SlotStorage reel = RodSlots.reel(rod);
        SlotStorage tackle = RodSlots.tackle(rod);
        ItemStack line = new ItemStack(Items.STRING);
        ItemStack hook = new ItemStack(FishingItems.IRON_HOOK.get());
        ItemStack bobber = new ItemStack(FishingItems.CORK_FLOAT.get());
        ItemStack worm = new ItemStack(Items.SPIDER_EYE);
        check(helper, !reel.mayPlace(0, line) && reel.mayPlace(0, new ItemStack(FishingItems.WOODEN_REEL.get())), "the seat takes reels");
        check(helper, tackle.mayPlace(RodSlots.LINE, line) && !tackle.mayPlace(RodSlots.HOOK, hook)
                && !tackle.mayPlace(RodSlots.BOBBER, bobber), "a line goes on without a reel; hook and bobber wait for it");
        reel.set(0, new ItemStack(FishingItems.WOODEN_REEL.get()));
        check(helper, tackle.mayPlace(RodSlots.LINE, line), "and on a reel");
        tackle.set(RodSlots.LINE, line.copy());
        check(helper, tackle.mayPlace(RodSlots.HOOK, hook) && tackle.mayPlace(RodSlots.BOBBER, bobber)
                && !tackle.mayPlace(RodSlots.BAIT, worm) && !tackle.mayPlace(RodSlots.LINE, hook), "hook and bobber on the line");
        tackle.set(RodSlots.HOOK, hook.copy());
        check(helper, tackle.mayPlace(RodSlots.BAIT, worm), "bait on the hook");
        check(helper, !RodTackle.line(rod).isEmpty() && RodTackle.hook(rod).name().equals("iron"),
                "the parts are in the rod's slots");
        RodParts parts = RodParts.of(rod);
        check(helper, parts != null && "wooden".equals(parts.reel()) && parts.line() && !parts.bobber() && "iron".equals(parts.hook()),
                "the look shows a wooden reel, a line and the hook, no float: " + parts);
        helper.succeed();
    }

    /**
     * A fresh blank has no tackle; what goes on is kept in the rod's own component, comes along on a copy (as a client receives
     * the stack) and follows every change.
     */
    static void rodKeepsItsTackle(GameTestHelper helper) {
        ItemStack rod = new ItemStack(FishingItems.ROD.get());
        check(helper, RodTackle.line(rod).isEmpty() && !RodData.hasLine(rod) && RodParts.of(rod) != null, "a fresh blank has none");
        RodTackle.slots(rod).setStackInSlot(RodTackle.LINE, new ItemStack(Items.STRING));
        RodTackle.slots(rod).setStackInSlot(RodTackle.HOOK, new ItemStack(FishingItems.BONE_HOOK.get()));
        check(helper, RodData.hasLine(rod) && "bone".equals(RodTackle.hook(rod).name()), "the rod keeps its line and hook");
        ItemStack copy = rod.copy();
        RodParts parts = RodParts.of(copy);
        check(helper, parts != null && parts.line() && "bone".equals(parts.hook()) && !parts.bobber(), "a copy shows them: " + parts);
        RodTackle.slots(rod).setStackInSlot(RodTackle.BOBBER, new ItemStack(FishingItems.CORK_FLOAT.get()));
        check(helper, RodTackle.bobber(rod).is(FishingItems.CORK_FLOAT.get()) && RodParts.of(rod).bobber(), "a change shows at once");
        helper.succeed();
    }

    /** Loot that gives a retired rod gives ours instead: same material, enchantments, share of wear. */
    static void retiredRodsInLoot(GameTestHelper helper) {
        ItemStack vanilla = new ItemStack(Items.FISHING_ROD);
        vanilla.enchant(Anglers.enchantment(helper, Enchantments.LURE), 2);
        vanilla.setDamageValue(vanilla.getMaxDamage() / 2);
        ObjectArrayList<ItemStack> loot = new ObjectArrayList<>();
        loot.add(vanilla);
        loot.add(new ItemStack(Items.COD));
        // Aquaculture's diamond rod, when it is installed.
        boolean aquaculture = Aquaculture.loaded();
        if (aquaculture) {
            ItemStack diamond = new ItemStack(Anglers.item("aquaculture", "diamond_fishing_rod"));
            diamond.setDamageValue(diamond.getMaxDamage() / 2);
            loot.add(diamond);
        }
        LootContext context = new LootContext.Builder(new LootParams.Builder(helper.getLevel()).create(LootContextParamSets.EMPTY))
                .create(java.util.Optional.empty());
        ObjectArrayList<ItemStack> modified = CommonHooks.modifyLoot(id("minecraft", "gameplay/fishing/junk"), loot, context);
        ItemStack first = modified.get(0);
        check(helper, first.is(FishingItems.ROD.get()) && RodData.material(first) == RodMaterial.WOODEN
                && first.getEnchantmentLevel(Anglers.enchantment(helper, Enchantments.LURE)) == 2, "vanilla's rod became our wooden blank: " + first.getComponents());
        check(helper, first.getDamageValue() == 0, "our rods never wear: " + first.getDamageValue());
        check(helper, modified.get(1).is(Items.COD), "the rest of the loot is left alone");
        if (aquaculture) {
            check(helper, modified.get(2).is(FishingItems.ROD.get()) && RodData.material(modified.get(2)) == RodMaterial.DIAMOND,
                    "Aquaculture's diamond rod became our diamond blank");
        }
        helper.succeed();
    }

    /** Vanilla's fisherman offers our wooden blank, enchanted, where its trade data says an enchanted fishing rod. */
    static void retiredRodsInTrades(GameTestHelper helper) {
        VillagerTrade trade = helper.getLevel().registryAccess().lookupOrThrow(Registries.VILLAGER_TRADE)
                .getValue(id("minecraft", "fisherman/3/emerald_enchanted_fishing_rod"));
        check(helper, trade != null, "vanilla's fisherman has the enchanted rod trade");
        Villager villager = EntityTypes.VILLAGER.create(helper.getLevel(), EntitySpawnReason.MOB_SUMMONED);
        Vec3 at = helper.absoluteVec(new Vec3(1.5D, 1.0D, 1.5D));
        villager.snapTo(at.x, at.y, at.z, 0.0F, 0.0F);
        LootParams params = new LootParams.Builder(helper.getLevel()).withParameter(LootContextParams.ORIGIN, at)
                .withParameter(LootContextParams.THIS_ENTITY, villager)
                .withParameter(LootContextParams.ADDITIONAL_COST_COMPONENT_ALLOWED, Unit.INSTANCE)
                .create(LootContextParamSets.VILLAGER_TRADE);
        // The trade drops a rod its enchanting left bare: draw until one is offered.
        MerchantOffer offer = null;
        for (int i = 0; i < 20 && offer == null; i++) {
            offer = trade.getOffer(new LootContext.Builder(params).create(Optional.empty()));
        }
        check(helper, offer != null, "the trade offers something");
        ItemStack sold = offer.getResult();
        check(helper, sold.is(FishingItems.ROD.get()) && RodData.material(sold) == RodMaterial.WOODEN && sold.isEnchanted(),
                "the fisherman sells our wooden blank, enchanted: " + sold.getComponents());
        check(helper, offer.getItemCostA().item().is(BuiltInRegistries.ITEM.wrapAsHolder(Items.EMERALD)) && offer.getMaxUses() == 3,
                "at vanilla's price: " + offer.getItemCostA());
        helper.succeed();
    }

    private static String name(ItemStack stack) {
        return key(stack.getHoverName());
    }

    private static String key(Component component) {
        return component != null && component.getContents() instanceof TranslatableContents translatable ? translatable.getKey() : "";
    }

    @SuppressWarnings("removal")
    private static Identifier id(String namespace, String path) {
        return Identifier.fromNamespaceAndPath(namespace, path);
    }

    private static void check(GameTestHelper helper, boolean condition, String what) {
        if (!condition) {
            helper.fail(what);
        }
    }
}
