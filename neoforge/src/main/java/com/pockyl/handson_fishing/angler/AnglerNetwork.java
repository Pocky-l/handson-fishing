package com.pockyl.handson_fishing.angler;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import com.pockyl.handson_fishing.HandsOnFishing;

/**
 * The server tells each player their own angling ({@link AnglerProgress}): on joining, and after every catch; and the players
 * around a fish leaving the bait how big to keep drawing it.
 */
public final class AnglerNetwork {
    private static final String VERSION = "1";

    private AnglerNetwork() {
    }

    public static void register(IEventBus modBus) {
        modBus.addListener((RegisterPayloadHandlersEvent event) -> event.registrar(VERSION)
                .playToClient(Sync.TYPE, Sync.CODEC, Sync::handle)
                .playToClient(FishSize.TYPE, FishSize.CODEC, FishSize::handle));
    }

    public static void sync(ServerPlayer player) {
        // A player without our channel (a test's player on a bare connection) is told nothing.
        if (player.connection.hasChannel(Sync.TYPE)) {
            PacketDistributor.sendToPlayer(player, new Sync(AnglerProgress.of(player).data().copy()));
        }
    }

    /** The players who see {@code fish} keep drawing it at {@code scale} for {@code ticks}: it swims off with no line to say so. */
    public static void fishSize(Entity fish, float scale, int ticks) {
        if (fish.level() instanceof net.minecraft.server.level.ServerLevel level) {
            FishSize message = new FishSize(fish.getId(), scale, ticks);
            for (ServerPlayer player : level.getChunkSource().chunkMap.getPlayers(fish.chunkPosition(), false)) {
                if (player.connection.hasChannel(FishSize.TYPE)) {
                    PacketDistributor.sendToPlayer(player, message);
                }
            }
        }
    }

    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            sync(player);
        }
    }

    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            sync(player);
        }
    }

    /** A fish's size kept for a while. */
    public record FishSize(int id, float scale, int ticks) implements CustomPacketPayload {
        static final Type<FishSize> TYPE = new Type<>(HandsOnFishing.id("angler_fish_size"));
        static final StreamCodec<FriendlyByteBuf, FishSize> CODEC = StreamCodec.of((buffer, message) -> write(message, buffer), FishSize::read);

        @Override
        public Type<FishSize> type() {
            return TYPE;
        }

        static void write(FishSize message, FriendlyByteBuf buffer) {
            buffer.writeVarInt(message.id);
            buffer.writeFloat(message.scale);
            buffer.writeVarInt(message.ticks);
        }

        static FishSize read(FriendlyByteBuf buffer) {
            return new FishSize(buffer.readVarInt(), buffer.readFloat(), buffer.readVarInt());
        }

        static void handle(FishSize message, IPayloadContext context) {
            context.enqueueWork(() -> FishSizes.hold(message.id, message.scale, message.ticks));
        }
    }

    /** The player's whole record. */
    public record Sync(CompoundTag data) implements CustomPacketPayload {
        static final Type<Sync> TYPE = new Type<>(HandsOnFishing.id("angler_sync"));
        static final StreamCodec<FriendlyByteBuf, Sync> CODEC = StreamCodec.of((buffer, message) -> write(message, buffer), Sync::read);

        @Override
        public Type<Sync> type() {
            return TYPE;
        }

        static void write(Sync message, FriendlyByteBuf buffer) {
            buffer.writeNbt(message.data);
        }

        static Sync read(FriendlyByteBuf buffer) {
            CompoundTag data = buffer.readNbt();
            return new Sync(data == null ? new CompoundTag() : data);
        }

        static void handle(Sync message, IPayloadContext context) {
            context.enqueueWork(() -> AnglerProgress.setClient(message.data));
        }
    }
}
