package com.pockyl.handson_fishing.compat.starcatcher;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.compat.Starcatcher;
import com.pockyl.handson_fishing.registry.FishingItems;
import com.pockyl.handson_fishing.rod.RodTackle;
import com.pockyl.handson_fishing.rod.Tackle;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Starcatcher's rods retired as vanilla's and Aquaculture's are: no recipe makes one (its rods' crafting and the smithing that skins
 * one are left out of crafting), and loot gives ours. Unlike theirs, a rod of
 * Starcatcher's already in a world does not stay as it is: it is no fishing rod of the game's (our look cannot be put on it) and its
 * minigame is gone with it, so the moment an angler holds one in the inventory it is rebuilt as our rod, its hook, bobber and bait
 * moved onto ours, string as the line it had, its enchantments and name kept. Reached only through {@link Starcatcher}.
 */
public final class StarcatcherRods {
    /** Its smithing that puts a skin on one of its rods (its result names no rod; the rod given back is the one put in). */
    private static final Identifier ROD_SMITHING = Identifier.fromNamespaceAndPath(Starcatcher.MOD_ID, "starcatcher_rod_smithing_recipe");
    /** Its recipes that make its rod: the crafting and the one from vanilla's rod. */
    private static final Set<Identifier> ROD_RECIPES = Set.of(Identifier.fromNamespaceAndPath(Starcatcher.MOD_ID, "starcatcher_rod"),
            Identifier.fromNamespaceAndPath(Starcatcher.MOD_ID, "rod_from_vanilla"));
    /** How often an angler's inventory is looked through for its rods, in ticks. */
    private static final int SWEEP_TICKS = 20;

    private StarcatcherRods() {
    }

    /**
     * Whether a recipe makes one of its rods (its crafting, the rod from vanilla's) or is the smithing that skins one: each takes or
     * makes one of its rods, so none of them is made any more. Known by id and kind: the recipes are sorted before the item tags
     * are bound, too early to ask what a recipe makes (its other rods come only from skinning its rod). Its guide's recipe, which
     * takes its rod, stays; ours makes the guide of a book and a fish.
     */
    public static boolean retiredRecipe(Identifier id, Recipe<?> recipe) {
        return ROD_RECIPES.contains(id) || ROD_SMITHING.equals(BuiltInRegistries.RECIPE_SERIALIZER.getKey(recipe.getSerializer()));
    }

    /** Takes its rods out of every creative tab (its own too), whatever data its tab's stacks carry. */
    public static void hideFromTabs(BuildCreativeModeTabContentsEvent event) {
        List<ItemStack> rods = new ArrayList<>();
        for (Set<ItemStack> entries : List.of(event.getParentEntries(), event.getSearchEntries())) {
            for (ItemStack stack : entries) {
                if (Starcatcher.isRod(stack.getItem())) {
                    rods.add(stack);
                }
            }
        }
        rods.forEach(stack -> event.remove(stack, CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS));
    }

    /** Every second, a rod of Starcatcher's in the angler's inventory is rebuilt as ours. */
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        Player player = event.getEntity();
        if (player.level().isClientSide() || player.tickCount % SWEEP_TICKS != 0) {
            return;
        }
        rebuildIn(player);
    }

    /** Rebuilds every rod of Starcatcher's in the player's inventory as ours; true when there was one. */
    public static boolean rebuildIn(Player player) {
        Inventory inventory = player.getInventory();
        boolean any = false;
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.isEmpty() || !Starcatcher.isRod(stack.getItem())) {
                continue;
            }
            List<ItemStack> spares = new ArrayList<>();
            inventory.setItem(slot, rebuild(stack, spares::add));
            spares.forEach(spare -> inventory.placeItemBackInInventory(spare, Prediction.SERVER_ONLY));
            any = true;
        }
        if (any) {
            player.sendSystemMessage(Component.translatable("message." + HandsOnFishing.MOD_ID + ".starcatcher.rod_rebuilt",
                    HandsOnFishing.sneakKey())
                    .withStyle(ChatFormatting.GRAY));
        }
        return any;
    }

    /**
     * Our rod in place of one of Starcatcher's: a wooden blank with string for its line (a pole, as its rod was a stick and string),
     * its hook, bobber and bait on our slots where they fit, and its enchantments, name and repair cost. What does not fit, and the
     * baits beyond the one our slot holds, go to {@code spare}.
     */
    public static ItemStack rebuild(ItemStack old, Consumer<ItemStack> spare) {
        ItemStack rod = new ItemStack(FishingItems.ROD.get());
        rod.copyFrom(old, DataComponents.ENCHANTMENTS);
        rod.copyFrom(old, DataComponents.CUSTOM_NAME);
        rod.copyFrom(old, DataComponents.LORE);
        rod.copyFrom(old, DataComponents.REPAIR_COST);
        RodTackle slots = RodTackle.slots(rod);
        slots.setStackInSlot(RodTackle.LINE, new ItemStack(Items.STRING));
        List<ItemStack> tackle = Starcatcher.rodTackle(old);
        int[] into = {RodTackle.HOOK, RodTackle.BOBBER, RodTackle.BAIT};
        for (int i = 0; i < into.length && i < tackle.size(); i++) {
            ItemStack part = tackle.get(i);
            if (part.isEmpty()) {
                continue;
            }
            if (Tackle.fits(into[i], part)) {
                slots.setStackInSlot(into[i], part.copyWithCount(1));
                part.shrink(1);
            }
            if (!part.isEmpty()) {
                spare.accept(part);
            }
        }
        return rod;
    }
}
