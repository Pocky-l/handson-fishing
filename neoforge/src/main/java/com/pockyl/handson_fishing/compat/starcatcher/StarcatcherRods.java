package com.pockyl.handson_fishing.compat.starcatcher;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.compat.Starcatcher;
import com.pockyl.handson_fishing.registry.FishingItems;
import com.pockyl.handson_fishing.rod.RodTackle;
import com.pockyl.handson_fishing.rod.Tackle;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Starcatcher's rods retired as vanilla's and Aquaculture's are: no recipe makes one, and loot gives ours. Unlike theirs, a rod of
 * Starcatcher's already in a world does not stay as it is: it is no fishing rod of the game's (our look cannot be put on it) and its
 * minigame is gone with it, so the moment an angler holds one in the inventory it is rebuilt as our rod, its hook, bobber and bait
 * moved onto ours, string as the line it had, its enchantments and name kept. Reached only through {@link Starcatcher}.
 */
public final class StarcatcherRods {
    /** Its smithing recipe that puts a skin on one of its rods (the result names no rod; the rod given back is the one put in). */
    private static final String ROD_SMITHING = "starcatcher:starcatcher_rod_smithing_recipe";
    /** How often an angler's inventory is looked through for its rods, in ticks. */
    private static final int SWEEP_TICKS = 20;

    private StarcatcherRods() {
    }

    /**
     * Leaves out the recipes that make one of its rods: its crafting, the rod from vanilla's, and the smithing that puts a skin on
     * one (each takes one of its rods, so none of them can be made any more).
     * Done on the recipes as read, before they are made, so the order of the data packs does not matter (Starcatcher's pack sorts
     * above ours). Its guide's recipe, which takes its rod, stays; ours makes the guide of a book and a fish.
     */
    public static void dropRecipes(Map<ResourceLocation, JsonElement> recipes) {
        int dropped = 0;
        for (Iterator<Map.Entry<ResourceLocation, JsonElement>> it = recipes.entrySet().iterator(); it.hasNext(); ) {
            JsonElement json = it.next().getValue();
            Item result = result(json);
            if ((result != null && Starcatcher.isRod(result)) || isRodSmithing(json)) {
                it.remove();
                dropped++;
            }
        }
        HandsOnFishing.LOGGER.debug("Left out {} recipes of Starcatcher's retired rods", dropped);
    }

    private static boolean isRodSmithing(JsonElement json) {
        return json.isJsonObject() && json.getAsJsonObject().has("type")
                && ROD_SMITHING.equals(json.getAsJsonObject().get("type").getAsString());
    }

    /** The item a recipe's JSON makes, null when it names none this game has. */
    @Nullable
    private static Item result(JsonElement json) {
        if (!json.isJsonObject() || !json.getAsJsonObject().has("result")) {
            return null;
        }
        JsonElement result = json.getAsJsonObject().get("result");
        String id = null;
        if (result.isJsonPrimitive()) {
            id = result.getAsString();
        } else if (result.isJsonObject()) {
            JsonObject object = result.getAsJsonObject();
            id = object.has("item") ? object.get("item").getAsString() : object.has("id") ? object.get("id").getAsString() : null;
        }
        ResourceLocation key = id == null ? null : ResourceLocation.tryParse(id);
        return key == null || !BuiltInRegistries.ITEM.containsKey(key) ? null : BuiltInRegistries.ITEM.get(key);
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
            spares.forEach(inventory::placeItemBackInInventory);
            any = true;
        }
        if (any) {
            player.displayClientMessage(Component.translatable("message." + HandsOnFishing.MOD_ID + ".starcatcher.rod_rebuilt",
                    HandsOnFishing.sneakKey())
                    .withStyle(ChatFormatting.GRAY), false);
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
        ItemStackHandler slots = RodTackle.slots(rod);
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
