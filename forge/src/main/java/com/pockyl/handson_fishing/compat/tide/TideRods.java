package com.pockyl.handson_fishing.compat.tide;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BeehiveBlock;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.items.ItemStackHandler;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.compat.Tide;
import com.pockyl.handson_fishing.rod.RetiredRods;
import com.pockyl.handson_fishing.rod.RodTackle;
import com.pockyl.handson_fishing.rod.Tackle;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Tide's rods in play. Its Beeline, which a harvested beehive drops now and then, pops out as our rod, as a retired rod in loot
 * does. A rod of Tide's already in a world (its thirteen, and vanilla's, which Tide makes one of its own) is rebuilt as ours in
 * the angler's inventory: it would cast Tide's line and run its minigame, and our rod's scene never opens on it. Its line, hook,
 * bobber and a bait move onto our slots. Only the facade's Tide reads touch Tide.
 */
public final class TideRods {
    private static final int SWEEP_TICKS = 20;

    private TideRods() {
    }

    /** A retired rod dropped inside a beehive or bee nest (Tide drops it there on harvest) becomes ours. */
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof ItemEntity item) || TideTackle.rod(item.getItem().getItem()) == null
                || !(event.getLevel().getBlockState(item.blockPosition()).getBlock() instanceof BeehiveBlock)) {
            return;
        }
        ItemStack replacement = RetiredRods.replacement(item.getItem());
        if (replacement != null) {
            item.setItem(replacement);
        }
    }

    /** Every second, a rod of Tide's in the angler's inventory is rebuilt as ours. */
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        Player player = event.player;
        if (event.phase != TickEvent.Phase.END || player.level().isClientSide() || player.tickCount % SWEEP_TICKS != 0) {
            return;
        }
        rebuildIn(player);
    }

    /** Rebuilds every rod of Tide's in the player's inventory as ours; true when there was one. */
    public static boolean rebuildIn(Player player) {
        Inventory inventory = player.getInventory();
        boolean any = false;
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.isEmpty() || !Tide.isRod(stack.getItem())) {
                continue;
            }
            List<ItemStack> spares = new ArrayList<>();
            ItemStack rod = rebuild(stack, spares::add);
            if (rod == null) {
                continue;
            }
            inventory.setItem(slot, rod);
            spares.forEach(inventory::placeItemBackInInventory);
            any = true;
        }
        if (any) {
            player.displayClientMessage(Component.translatable("message." + HandsOnFishing.MOD_ID + ".tide.rod_rebuilt",
                    HandsOnFishing.sneakKey())
                    .withStyle(ChatFormatting.GRAY), false);
        }
        return any;
    }

    /**
     * Our rod in place of one of Tide's: the blank of its material (with its enchantments, name and wear), its line (string when
     * it has none), hook, bobber and one bait on our slots where they fit. What does not fit, and the baits beyond the one our
     * slot holds, go to {@code spare}. Null for a stack that is not a rod of Tide's.
     */
    public static ItemStack rebuild(ItemStack old, Consumer<ItemStack> spare) {
        ItemStack rod = RetiredRods.replacement(old);
        if (rod == null) {
            return null;
        }
        List<ItemStack> parts = Tide.rodTackle(old);
        ItemStackHandler slots = RodTackle.slots(rod);
        slots.setStackInSlot(RodTackle.LINE, new ItemStack(Items.STRING));
        int[] into = {RodTackle.LINE, RodTackle.HOOK, RodTackle.BOBBER};
        for (int i = 0; i < parts.size(); i++) {
            ItemStack part = parts.get(i).copy();
            if (part.isEmpty()) {
                continue;
            }
            int target = i < into.length ? into[i] : RodTackle.BAIT;
            boolean free = target == RodTackle.LINE ? slots.getStackInSlot(target).is(Items.STRING) : slots.getStackInSlot(target).isEmpty();
            if (free && Tackle.fits(target, part)) {
                slots.setStackInSlot(target, part.copyWithCount(1));
                part.shrink(1);
            }
            if (!part.isEmpty()) {
                spare.accept(part);
            }
        }
        return rod;
    }
}
