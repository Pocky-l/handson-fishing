package com.pockyl.handson_fishing.station;

import com.pockyl.diegesis.api.Diegesis;
import com.pockyl.diegesis.api.state.StationSchema;
import com.pockyl.diegesis.api.station.StationType;
import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.registry.FishingItems;

import java.util.function.BooleanSupplier;

/**
 * The angler's journal: a use with it in hand opens it before the eyes, a book and nothing else. What it says is the client's
 * (the angler's own record, synced by the server): every fish, where and on what it bites, the best caught; the angler's level and
 * goals. Tracked hands (VR) have no such station but the book itself in the air.
 */
public final class JournalStation {
    private static StationType type;
    /** The client's: whether a journal used now hangs in the air for tracked hands (VR) instead of opening here. */
    private static BooleanSupplier hangs = () -> false;

    private JournalStation() {
    }

    public static void register() {
        type = Diegesis.station(HandsOnFishing.id("journal"))
                .heldItem(FishingItems.JOURNAL)
                .openWhenHeld((player, hand, stack) -> !player.level().isClientSide() || !hangs.getAsBoolean())
                .schema(StationSchema.builder().build())
                .leaveWhenHurt()
                .register();
    }

    public static void hangsInstead(BooleanSupplier when) {
        hangs = when;
    }

    public static StationType type() {
        return type;
    }
}
