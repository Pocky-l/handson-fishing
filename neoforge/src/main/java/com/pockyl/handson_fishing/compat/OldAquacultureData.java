package com.pockyl.handson_fishing.compat;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import com.pockyl.handson_fishing.angler.Catches;
import com.pockyl.handson_fishing.registry.FishingComponents;
import com.pockyl.handson_fishing.registry.FishingItems;
import com.pockyl.handson_fishing.rod.RodTackle;

/**
 * Rods built and fish landed while the mod was Aquaculture's addon keep their parts and weights in Aquaculture's components
 * ({@code aquaculture:rod_inventory}, {@code aquaculture:fish_weight}), read from there while it is installed. Those in a
 * player's inventory are moved into ours ({@code rod_tackle}, {@code fish_weight}) every few seconds while Aquaculture is
 * there, and those in a chest or any container as a player opens it, so a world that loses Aquaculture later keeps them.
 */
public final class OldAquacultureData {
    /** How often a player's inventory is looked through, ticks; players are spread over it by their id. */
    private static final int EVERY = 100;

    private OldAquacultureData() {
    }

    public static void onTick(PlayerTickEvent.Post event) {
        if (!Aquaculture.loaded() || !(event.getEntity() instanceof ServerPlayer player) || (player.tickCount + player.getId()) % EVERY != 0) {
            return;
        }
        move(player.getInventory());
    }

    /** A container a player opens: its old rods and fish moved, the container told so that it is saved. */
    public static void onOpen(PlayerContainerEvent.Open event) {
        if (!Aquaculture.loaded() || !(event.getEntity() instanceof ServerPlayer)) {
            return;
        }
        for (Slot slot : event.getContainer().slots) {
            if (move(slot.getItem())) {
                slot.setChanged();
            }
        }
    }

    /** Every old rod and fish in {@code inventory} moved into our components. Public for the tests. */
    public static void move(Inventory inventory) {
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            move(inventory.getItem(i));
        }
    }

    /** One stack moved; true when it changed. */
    private static boolean move(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        if (stack.is(FishingItems.ROD.get())) {
            boolean old = Aquaculture.oldTackle(stack) != null;
            RodTackle.moveOld(stack);
            return old;
        }
        boolean weighed = stack.has(FishingComponents.FISH_WEIGHT.get());
        Catches.moveOldWeight(stack);
        return !weighed && stack.has(FishingComponents.FISH_WEIGHT.get());
    }
}
