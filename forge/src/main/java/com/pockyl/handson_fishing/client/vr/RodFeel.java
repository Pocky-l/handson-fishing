package com.pockyl.handson_fishing.client.vr;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;

import com.pockyl.diegesis.api.client.HandFeel;
import com.pockyl.diegesis.api.client.WorldHands;
import com.pockyl.handson_fishing.Config;
import com.pockyl.handson_fishing.client.tackle.TackleView;
import com.pockyl.handson_fishing.tackle.AnglerLink;
import com.pockyl.handson_fishing.tackle.TackleEntity;
import com.pockyl.handson_fishing.tackle.TackleState;

/**
 * What the hands feel of the line (VR): each touch at the moment of its sound, so the cues ask for them where they make it
 * ({@code WaterCues}). Only of the player's own line, and always in single touches with a rest between: a controller that buzzes
 * on tells nothing. As strong as the config has it, nothing at 0.
 */
public final class RodFeel {
    /** The line running off the reel: ticks between two touches grow by one every so many of them, up to the longest. */
    private static final int RUNS_SLOWER = 3;
    private static final int RUNS_SLOWEST = 5;
    /** The line tightens before it creaks: from this tension a faint touch every so many ticks. */
    private static final float TIGHTENS = 0.35F;
    private static final float CREAKS = 0.45F;
    private static final int TIGHTENS_EVERY = 14;

    private static int runs;
    private static int runsNext;

    private RodFeel() {
    }

    /** One touch in that hand, as strong as the config has it. */
    public static void feel(InteractionHand hand, HandFeel feel, float share) {
        float strength = share * Config.vrHaptics();
        if (strength > 0.0F) {
            WorldHands.feel(hand, feel, Math.min(1.0F, strength));
        }
    }

    /** The hand on the rod feels it, when {@code tackle} is on the local player's own line. */
    public static void rod(TackleEntity tackle, HandFeel feel, float share) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || tackle != AnglerLink.of(player) || !WorldHands.isTracking()) {
            return;
        }
        InteractionHand hand = AnglerLink.rodHand(player);
        if (hand != null) {
            feel(hand, feel, share);
        }
    }

    /** One of the tackle's events, as its cue is made. */
    public static void onEvent(TackleEntity tackle, byte id) {
        switch (id) {
            case TackleEntity.NIBBLE_EVENT -> rod(tackle, HandFeel.TICK, 1.0F);
            case TackleEntity.SHAKE_EVENT -> rod(tackle, HandFeel.KNOCK, 0.8F);
            case TackleEntity.TORN_EVENT, TackleEntity.THROWN_EVENT, TackleEntity.GONE_EVENT -> rod(tackle, HandFeel.CLICK, 1.0F);
            case TackleEntity.TURNED_EVENT -> rod(tackle, HandFeel.POP, 0.8F);
            default -> {
                if (id >= TackleEntity.STATE_EVENT) {
                    entered(tackle, TackleState.byId(id - TackleEntity.STATE_EVENT));
                }
            }
        }
    }

    private static void entered(TackleEntity tackle, TackleState state) {
        switch (state) {
            case SETTLE, SINK -> rod(tackle, HandFeel.TICK, 0.7F);
            case SNAG -> rod(tackle, HandFeel.BUMP, 0.8F);
            case TAKE, HIT, FIGHT -> rod(tackle, HandFeel.THUD, 1.0F);
            default -> {
            }
        }
    }

    /** What is felt of a line between its events, once a tick. */
    public static void tick(TackleEntity tackle, TackleView view) {
        TackleState state = tackle.state();
        if (tackle != AnglerLink.of(Minecraft.getInstance().player)) {
            return;
        }
        if (state != TackleState.FLIGHT || tackle.pole()) {
            runs = 0;
            runsNext = 0;
        } else if (tackle.tickCount >= runsNext) {
            // The line runs off the reel, fast at first.
            rod(tackle, HandFeel.TICK, Math.max(0.35F, 0.8F - 0.05F * runs));
            runsNext = tackle.tickCount + Math.min(RUNS_SLOWEST, 1 + runs / RUNS_SLOWER);
            runs++;
        }
        float tension = view.tension(1.0F);
        if (state == TackleState.FIGHT && tension > TIGHTENS && tension <= CREAKS && tackle.tickCount % TIGHTENS_EVERY == 0) {
            rod(tackle, HandFeel.BUMP, 0.25F);
        }
    }
}
