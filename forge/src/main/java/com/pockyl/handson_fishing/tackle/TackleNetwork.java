package com.pockyl.handson_fishing.tackle;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

import com.pockyl.handson_fishing.HandsOnFishing;

import java.util.Optional;
import java.util.function.Supplier;

/**
 * What a client tells the server about its tackle that a use of the item cannot say: a spoon's strike. The angler holds use to
 * reel, so the game's repeat of the held button would hook every fish that hits the spoon; only the client knows the button was
 * let go and pressed again, so it sends the strike on its own.
 */
public final class TackleNetwork {
    private static final String VERSION = "1";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(HandsOnFishing.id("tackle"), () -> VERSION,
            VERSION::equals, VERSION::equals);

    private TackleNetwork() {
    }

    public static void register() {
        CHANNEL.registerMessage(0, Strike.class, Strike::write, Strike::read, Strike::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
    }

    /** From the client: a fresh click while a fish has the spoon. */
    public static void strike() {
        CHANNEL.sendToServer(new Strike());
    }

    /** A spoon's strike; the server checks the fish still has it. */
    public record Strike() {
        static void write(Strike message, FriendlyByteBuf buffer) {
        }

        static Strike read(FriendlyByteBuf buffer) {
            return new Strike();
        }

        static void handle(Strike message, Supplier<NetworkEvent.Context> context) {
            ServerPlayer player = context.get().getSender();
            context.get().enqueueWork(() -> {
                TackleEntity tackle = player == null ? null : AnglerLink.of(player);
                if (tackle != null) {
                    tackle.strikeSpoon(player);
                }
            });
            context.get().setPacketHandled(true);
        }
    }
}
