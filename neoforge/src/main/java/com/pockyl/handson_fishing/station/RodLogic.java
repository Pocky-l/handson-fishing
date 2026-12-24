package com.pockyl.handson_fishing.station;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.ItemStack;

import com.pockyl.diegesis.api.state.SlotRef;
import com.pockyl.handson_fishing.rod.Dyes;
import com.pockyl.diegesis.api.state.StationState;
import com.pockyl.diegesis.api.station.StationContext;
import com.pockyl.diegesis.api.station.StationLogic;
import com.pockyl.handson_fishing.rod.BlankMaterials;
import com.pockyl.handson_fishing.rod.RodSkins;

import java.util.List;

/**
 * The rod's held scene on the server. Parts go on and come off through the rod's own slots ({@link RodSlots}); what hangs on a
 * part comes off with it, back to the player: hook, bait, bobber and spoon with the line, bait with the hook. The reel takes only
 * the spoon along (a pole cannot cast one): the line stays, tied to the tip again. A material carried to the blank installs it, a template
 * dresses it in its skin ({@link RodSkins});
 * a dye carried to the line, the float or the spoon colours it, mixed with its colour as the crafting grid mixes it.
 */
public final class RodLogic implements StationLogic {
    public RodLogic(StationContext station) {
    }

    @Override
    public void onTaken(StationContext station, Player player, SlotRef slot, ItemStack stack) {
        StationState state = station.state();
        if (RodStation.TACKLE.equals(slot.group()) && slot.index() == RodSlots.LINE) {
            giveBack(state, player, RodSlots.HOOK, RodSlots.BAIT, RodSlots.BOBBER);
            giveBackLure(state, player);
        } else if (RodStation.TACKLE.equals(slot.group()) && slot.index() == RodSlots.HOOK) {
            giveBack(state, player, RodSlots.BAIT);
        } else if (RodStation.REEL.equals(slot.group())) {
            // A pole cannot cast a spoon: it comes off with the reel; the line stays, tied to the tip.
            giveBackLure(state, player);
        }
    }

    private static void giveBackLure(StationState state, Player player) {
        SlotRef ref = SlotRef.of(RodStation.LURE, 0);
        ItemStack lure = state.getItem(ref);
        if (!lure.isEmpty()) {
            state.setItem(ref, ItemStack.EMPTY);
            player.getInventory().placeItemBackInInventory(lure.copy(), net.minecraft.util.Prediction.PREDICTED);
        }
    }

    @Override
    public void onCustomAction(StationContext station, Player player, String action, CompoundTag data) {
        if (RodStation.ACTION_DYE.equals(action)) {
            dye(station.state(), player, data.getIntOr(RodStation.PART, 0));
            return;
        }
        if (!RodStation.ACTION_INSTALL.equals(action)) {
            return;
        }
        ItemStack carried = player.inventoryMenu.getCarried();
        ItemStack oldSkin = RodSkins.dress(station.heldStack(), carried);
        if (oldSkin != null) {
            player.inventoryMenu.setCarried(carried.isEmpty() ? ItemStack.EMPTY : carried);
            if (!oldSkin.isEmpty()) {
                player.getInventory().placeItemBackInInventory(oldSkin, net.minecraft.util.Prediction.PREDICTED);
            }
            player.level().playSound(null, player.getX(), player.getEyeY(), player.getZ(), SoundEvents.SMITHING_TABLE_USE,
                    SoundSource.PLAYERS, 0.6F, 1.5F);
            return;
        }
        if (BlankMaterials.install(station.heldStack(), BlankMaterials.paidWith(player, carried))) {
            player.inventoryMenu.setCarried(carried.isEmpty() ? ItemStack.EMPTY : carried);
            player.level().playSound(null, player.getX(), player.getEyeY(), player.getZ(), SoundEvents.SMITHING_TABLE_USE,
                    SoundSource.PLAYERS, 0.6F, 1.25F);
        }
    }

    private static void dye(StationState state, Player player, int part) {
        if (part != RodSlots.LINE && part != RodSlots.BOBBER && part != RodStation.LURE_PART) {
            return;
        }
        ItemStack carried = player.inventoryMenu.getCarried();
        SlotRef ref = part == RodStation.LURE_PART ? SlotRef.of(RodStation.LURE, 0) : SlotRef.of(RodStation.TACKLE, part);
        ItemStack tackle = state.getItem(ref);
        if (!(carried.getItem() instanceof DyeItem dye) || !Dyes.dyeable(tackle)) {
            return;
        }
        state.setItem(ref, Dyes.dye(tackle, List.of(carried.get(net.minecraft.core.component.DataComponents.DYE))));
        if (!player.getAbilities().instabuild) {
            carried.shrink(1);
            player.inventoryMenu.setCarried(carried.isEmpty() ? ItemStack.EMPTY : carried);
        }
        player.level().playSound(null, player.getX(), player.getEyeY(), player.getZ(), SoundEvents.DYE_USE, SoundSource.PLAYERS, 0.6F,
                1.1F);
    }

    private static void giveBack(StationState state, Player player, int... tackle) {
        for (int index : tackle) {
            SlotRef ref = SlotRef.of(RodStation.TACKLE, index);
            ItemStack part = state.getItem(ref);
            if (!part.isEmpty()) {
                state.setItem(ref, ItemStack.EMPTY);
                player.getInventory().placeItemBackInInventory(part.copy(), net.minecraft.util.Prediction.PREDICTED);
            }
        }
    }
}
