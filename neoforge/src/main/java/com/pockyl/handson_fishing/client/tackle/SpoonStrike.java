package com.pockyl.handson_fishing.client.tackle;

import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.jetbrains.annotations.Nullable;
import com.mojang.blaze3d.platform.InputConstants;

import com.pockyl.handson_fishing.client.vr.RodHandling;
import com.pockyl.handson_fishing.tackle.AnglerLink;
import com.pockyl.handson_fishing.tackle.TackleEntity;
import com.pockyl.handson_fishing.tackle.TackleNetwork;
import com.pockyl.handson_fishing.tackle.TackleState;

/**
 * The angler's own client while a fish has their spoon: the held use (the reel) is dropped, as the fish holds the line, and a
 * click after the button was let go is the strike, sent to the server. A button held through the hit never hooks the fish. In
 * tracked hands (VR) no click does: the rod is lifted.
 */
public final class SpoonStrike {
    /** The hit being watched: the tackle's id, or -1. */
    private static int watching = -1;
    /** Whether the use button was up at some moment since the fish took the spoon. */
    private static boolean released;
    private static boolean sent;

    private SpoonStrike() {
    }

    public static void onTick(ClientTickEvent.Pre event) {
        TackleEntity hit = ownHit();
        if (hit == null) {
            watching = -1;
            return;
        }
        boolean down = Minecraft.getInstance().options.keyUse.isDown();
        if (watching != hit.getId()) {
            watching = hit.getId();
            released = !down;
            sent = false;
        } else if (!down) {
            released = true;
        }
    }

    /** A press or a release of the use button seen as it happens: a quick let go between two ticks still counts. */
    public static void onMouse(InputEvent.MouseButton.Pre event) {
        if (event.getAction() == InputConstants.RELEASE && Minecraft.getInstance().options.keyUse.matchesMouse(new net.minecraft.client.input.MouseButtonEvent(0.0D, 0.0D, event.getMouseButtonInfo()))) {
            letGo();
        }
    }

    public static void onKey(InputEvent.Key event) {
        if (event.getAction() == InputConstants.RELEASE && Minecraft.getInstance().options.keyUse.matches(event.getKeyEvent())) {
            letGo();
        }
    }

    /** The game's use while a fish has the spoon: never a turn of the reel; after a let go, the strike. */
    public static void onUse(InputEvent.InteractionKeyMappingTriggered event) {
        if (!event.isUseItem()) {
            return;
        }
        TackleEntity hit = ownHit();
        if (hit == null) {
            return;
        }
        event.setCanceled(true);
        event.setSwingHand(false);
        if (watching == hit.getId() && released && !sent && !RodHandling.works()) {
            sent = true;
            TackleNetwork.strike();
        }
    }

    private static void letGo() {
        if (watching >= 0) {
            released = true;
        }
    }

    /** The angler's own tackle while a fish holds its spoon; null otherwise. */
    @Nullable
    private static TackleEntity ownHit() {
        Minecraft minecraft = Minecraft.getInstance();
        TackleEntity tackle = minecraft.player == null ? null : AnglerLink.of(minecraft.player);
        return tackle != null && tackle.state() == TackleState.HIT ? tackle : null;
    }
}
