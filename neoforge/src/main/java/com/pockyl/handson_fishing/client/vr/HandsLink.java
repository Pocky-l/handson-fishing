package com.pockyl.handson_fishing.client.vr;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import com.pockyl.handson_fishing.hands.HandsNetwork;

/** The client's end of the hands' channel: a server without it still has the player, who then fishes by the buttons. */
public final class HandsLink {
    private HandsLink() {
    }

    /** Whether the server heeds tracked hands. */
    public static boolean available() {
        ClientPacketListener listener = Minecraft.getInstance().getConnection();
        return listener != null && HandsNetwork.present(listener.getConnection());
    }

    /** Sends one of {@link HandsNetwork}'s messages; nothing to a server that knows none. True when it went out. */
    public static boolean send(CustomPacketPayload message) {
        if (!available()) {
            return false;
        }
        HandsNetwork.send(message);
        return true;
    }
}
