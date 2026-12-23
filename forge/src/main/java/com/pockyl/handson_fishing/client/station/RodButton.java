package com.pockyl.handson_fishing.client.station;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraftforge.event.TickEvent;
import org.jetbrains.annotations.Nullable;

import com.pockyl.diegesis.api.client.DiegesisClient;
import com.pockyl.diegesis.api.client.HandFeel;
import com.pockyl.diegesis.api.client.WorldHands;
import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.client.vr.RodFeel;
import com.pockyl.handson_fishing.hands.ButtonPress;
import com.pockyl.handson_fishing.mixin.client.KeyMappingAccessor;
import com.pockyl.handson_fishing.tackle.AnglerLink;

import java.lang.reflect.Method;

/**
 * The inventory button with a rod in a tracked hand (VR): a short press opens the rod's scene on that hand and closes it, a held one
 * opens the inventory. The key's clicks are taken off it before the game sees them, only while all of that applies, and a press that
 * turns out to be for the inventory is given back to the key, so whatever the game or another mod opens by it opens as ever.
 *
 * <p>Vivecraft presses a binding's key mapping as the controller's button goes down and lets it go a tick after the button is up, which
 * forgets a click nobody took: so the key is looked at every frame, not only in ticks. A pick off its wheel of keys, or a gesture bound
 * to one, is a click that cannot be held, and names the inventory: that is what it opens.
 */
public final class RodButton {
    private static final ButtonPress PRESS = new ButtonPress();
    /** The game is to have a press of its key in the coming tick. */
    private static boolean owed;
    private static long lastLook;

    private RodButton() {
    }

    /** After Vivecraft read the controllers for this frame. */
    public static void onFrame(TickEvent.RenderTickEvent event) {
        if (event.phase == TickEvent.Phase.START) {
            look(Minecraft.getInstance());
        }
    }

    /** Before the game looks at its keys. */
    public static void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.START) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        look(minecraft);
        if (owed) {
            owed = false;
            ((KeyMappingAccessor) minecraft.options.keyInventory).handsonfishing$setClickCount(1);
        }
    }

    private static void look(Minecraft minecraft) {
        long now = System.nanoTime();
        double passed = (now - lastLook) / 1.0E9D;
        lastLook = now;
        LocalPlayer player = minecraft.player;
        if (player == null || !player.isAlive() || minecraft.screen != null || minecraft.getOverlay() != null) {
            // Something else came up meanwhile: the press is over, and what it was for with it.
            PRESS.forget();
            owed = false;
            return;
        }
        InteractionHand rodHand = rodHand(player);
        if (rodHand == null) {
            // The rod left the hand with the button down: it is the inventory's after all.
            owed |= PRESS.waits();
            PRESS.forget();
            return;
        }
        KeyMapping key = minecraft.options.keyInventory;
        boolean clicked = false;
        while (key.consumeClick()) {
            clicked = true;
        }
        if (clicked && !PRESS.waits() && !Controllers.holds(minecraft, key)) {
            closeScene(player, rodHand);
            owed = true;
            return;
        }
        switch (PRESS.look(clicked, key.isDown(), passed)) {
            case SHORT -> turn(player, rodHand);
            case HELD -> {
                for (InteractionHand hand : InteractionHand.values()) {
                    RodFeel.feel(hand, HandFeel.CLICK, 1.0F);
                }
                closeScene(player, rodHand);
                owed = true;
            }
            default -> {
            }
        }
    }

    /** The hand with the rod the button is about now; null when the key is the game's alone. */
    @Nullable
    private static InteractionHand rodHand(LocalPlayer player) {
        InteractionHand hand = WorldHands.isTracking() && !player.isSpectator() && !DiegesisClient.isFocused() ? AnglerLink.rodHand(player) : null;
        if (hand == null || isOpen(player, hand)) {
            return hand;
        }
        InteractionHand other = hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        return AnglerLink.fishing(player) || player.isUsingItem() || isOpen(player, other) ? null : hand;
    }

    private static boolean isOpen(LocalPlayer player, InteractionHand hand) {
        return DiegesisClient.heldStation(player.getItemInHand(hand)).isPresent();
    }

    /** Opens the rod's scene, or closes it. A press that opens nothing is the inventory's: none is lost. */
    private static void turn(LocalPlayer player, InteractionHand rodHand) {
        InteractionHand free = rodHand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        if (closeScene(player, rodHand)) {
            RodFeel.feel(free, HandFeel.CLICK, 1.0F);
        } else if (DiegesisClient.openHeldByGesture(rodHand)) {
            RodFeel.feel(free, HandFeel.POP, 1.0F);
        } else {
            owed = true;
            return;
        }
        RodFeel.feel(rodHand, HandFeel.TICK, 1.0F);
    }

    private static boolean closeScene(LocalPlayer player, InteractionHand rodHand) {
        return isOpen(player, rodHand) && DiegesisClient.closeHeld();
    }

    /** Vivecraft's own word on whether a button of a controller holds a key down; it has no API for that. */
    private static final class Controllers {
        @Nullable
        private static final Method GET;
        @Nullable
        private static final Method ACTION;
        @Nullable
        private static final Method PRESSED;

        static {
            Method get = null;
            Method action = null;
            Method pressed = null;
            try {
                Class<?> controllers = Class.forName("org.vivecraft.client_vr.provider.MCVR");
                get = controllers.getMethod("get");
                action = controllers.getMethod("getInputAction", KeyMapping.class);
                pressed = action.getReturnType().getMethod("isButtonPressed");
            } catch (ClassNotFoundException e) {
                // Hands of another mod: every press is taken for a button's.
            } catch (ReflectiveOperationException | LinkageError e) {
                HandsOnFishing.LOGGER.warn("Vivecraft does not say which buttons are pressed: its wheel opens the rod's scene, not the inventory", e);
                get = null;
            }
            GET = get;
            ACTION = action;
            PRESSED = pressed;
        }

        /** Whether a button or a key of the keyboard is behind the click, so that it can be held. */
        static boolean holds(Minecraft minecraft, KeyMapping key) {
            if (GET == null || ACTION == null || PRESSED == null) {
                return true;
            }
            InputConstants.Key bound = key.getKey();
            if (bound.getType() == InputConstants.Type.KEYSYM && bound.getValue() >= 0
                    && InputConstants.isKeyDown(minecraft.getWindow().getWindow(), bound.getValue())) {
                return true;
            }
            try {
                Object controllers = GET.invoke(null);
                Object action = controllers == null ? null : ACTION.invoke(controllers, key);
                return action == null || (boolean) PRESSED.invoke(action);
            } catch (ReflectiveOperationException e) {
                return true;
            }
        }
    }
}
