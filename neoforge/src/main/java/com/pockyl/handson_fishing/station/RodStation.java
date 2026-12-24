package com.pockyl.handson_fishing.station;

import com.pockyl.diegesis.api.Diegesis;
import com.pockyl.diegesis.api.state.ControlSpec;
import com.pockyl.diegesis.api.state.SlotRules;
import com.pockyl.diegesis.api.state.StationSchema;
import com.pockyl.diegesis.api.station.StationType;
import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.registry.FishingItems;
import com.pockyl.handson_fishing.tackle.AnglerLink;

/**
 * The rod's held scene: Shift + use with the rod opens it in front of the face, the rod across the view. The player puts the
 * reel, line, hook, bobber, bait and a spoon on, takes them off, installs a blank material, and rolls the rod about its length. A plain
 * use still casts; with the line out it reels in and never opens the scene.
 */
public final class RodStation {
    public static final String REEL = "reel";
    public static final String TACKLE = "tackle";
    /** The lure at the line's end (a spoon), in place of the float and the hook. */
    public static final String LURE = "lure";
    public static final String TURN = "turn";
    /** A material or a skin's template carried to the blank: install it. */
    public static final String ACTION_INSTALL = "install";
    /** A dye carried to the line or the float: colour it ({@code part}: the tackle slot). */
    public static final String ACTION_DYE = "dye";
    public static final String PART = "part";
    /** The dye action's {@code part} for the spoon, past the tackle slots. */
    public static final int LURE_PART = 8;
    /** How far the rod starts rolled about its length: the reel's crank side turned to the eyes. */
    public static final float START_TURN = -45.0F;

    private static StationType type;

    private RodStation() {
    }

    public static void register() {
        type = Diegesis.station(HandsOnFishing.id("rod"))
                .heldItem(FishingItems.ROD)
                .openWhenHeld((player, hand, stack) -> player.isSecondaryUseActive() && !AnglerLink.fishing(player))
                .schema(StationSchema.builder()
                        .slots(REEL, 1, SlotRules.DEFAULT.kept().maxStack(1))
                        .slots(TACKLE, 4, SlotRules.DEFAULT.kept())
                        .slots(LURE, 1, SlotRules.DEFAULT.kept().maxStack(1))
                        .control(TURN, ControlSpec.range(-180.0F, 180.0F, START_TURN))
                        .build())
                .heldSlots(REEL, RodSlots::reel)
                .heldSlots(TACKLE, RodSlots::tackle)
                .heldSlots(LURE, RodSlots::lure)
                .logic(RodLogic::new)
                .leaveWhenHurt()
                .register();
    }

    public static StationType type() {
        return type;
    }
}
