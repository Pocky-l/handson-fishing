package com.pockyl.handson_fishing.tackle;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import com.pockyl.handson_fishing.HandsOnFishing;

/**
 * What a client tells the server about its tackle that a use of the item cannot say: a spoon's strike. The angler holds use to
 * reel, so the game's repeat of the held button would hook every fish that hits the spoon; only the client knows the button was
 * let go and pressed again, so it sends the strike on its own.
 */
public final class TackleNetwork {
    /** 2: the tackle tells the line out of a tracked hand (1.2.0); an older side does not know that value of the entity. */
    private static final String VERSION = "2";

    private TackleNetwork() {
    }

    public static void register(IEventBus modBus) {
        modBus.addListener((RegisterPayloadHandlersEvent event) -> event.registrar(VERSION)
                .playToServer(Strike.TYPE, Strike.CODEC, Strike::handle));
    }

    /** From the client: a fresh click while a fish has the spoon. */
    public static void strike() {
        net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(new Strike());
    }

    /** A spoon's strike; the server checks the fish still has it. */
    public record Strike() implements CustomPacketPayload {
        static final Type<Strike> TYPE = new Type<>(HandsOnFishing.id("tackle_strike"));
        static final StreamCodec<FriendlyByteBuf, Strike> CODEC = StreamCodec.of((buffer, message) -> write(message, buffer), Strike::read);

        @Override
        public Type<Strike> type() {
            return TYPE;
        }

        static void write(Strike message, FriendlyByteBuf buffer) {
        }

        static Strike read(FriendlyByteBuf buffer) {
            return new Strike();
        }

        static void handle(Strike message, IPayloadContext context) {
            ServerPlayer player = context.player() instanceof ServerPlayer sender ? sender : null;
            context.enqueueWork(() -> {
                TackleEntity tackle = player == null ? null : AnglerLink.of(player);
                if (tackle != null) {
                    tackle.strikeSpoon(player);
                }
            });
        }
    }
}
