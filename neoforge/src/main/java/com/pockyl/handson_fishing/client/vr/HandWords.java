package com.pockyl.handson_fishing.client.vr;

import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;

import com.pockyl.diegesis.api.client.WorldHands;
import com.pockyl.handson_fishing.HandsOnFishing;

/**
 * The words of the mod for a player with tracked hands (VR): a text that names a mouse button or a key has a second one under its key
 * and {@code .vr}, which names what the hand does. Told apart here, on the player's own client: a server sends everybody the same
 * hint and need not know who wears a headset.
 */
public final class HandWords {
    private static final String VR = ".vr";
    private static final String HINTS = "hint." + HandsOnFishing.MOD_ID + ".";

    private HandWords() {
    }

    /** {@code text} as this player does it: its {@code .vr} words when their hands are tracked and it has some, else as it is. */
    public static Component of(Component text) {
        if (!WorldHands.isTracking() || !(text.getContents() instanceof TranslatableContents words) || !Language.getInstance().has(words.getKey() + VR)) {
            return text;
        }
        if (words.getKey().startsWith(HINTS) && !HandsLink.available()) {
            // The hints tell of the line in the water, and a server that hears no hands is fished on by the buttons.
            return text;
        }
        MutableComponent by = Component.translatable(words.getKey() + VR, words.getArgs()).withStyle(text.getStyle());
        text.getSiblings().forEach(by::append);
        return by;
    }

    /** Hints and messages of the server, over the hotbar as in the chat. */
    public static void onMessage(ClientChatReceivedEvent.System event) {
        event.setMessage(of(event.getMessage()));
    }
}
