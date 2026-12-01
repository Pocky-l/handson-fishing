package com.pockyl.handson_fishing.station;

import com.pockyl.diegesis.api.Diegesis;
import com.pockyl.diegesis.api.state.StationSchema;
import com.pockyl.diegesis.api.station.StationType;
import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.registry.FishingItems;

/**
 * The angler's journal: a use with it in hand opens it before the eyes, a book and nothing else. What it says is the client's
 * (the angler's own record, synced by the server): every fish, where and on what it bites, the best caught; the angler's level and
 * goals.
 */
public final class JournalStation {
    private static StationType type;

    private JournalStation() {
    }

    public static void register() {
        type = Diegesis.station(HandsOnFishing.id("journal"))
                .heldItem(FishingItems.JOURNAL)
                .openWhenHeld((player, hand, stack) -> true)
                .schema(StationSchema.builder().build())
                .leaveWhenHurt()
                .register();
    }

    public static StationType type() {
        return type;
    }
}
