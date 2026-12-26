package com.pockyl.handson_fishing.angler;

import net.minecraft.core.registries.BuiltInRegistries;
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

import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;

import com.pockyl.handson_fishing.HandsOnFishing;

import java.util.HashMap;
import java.util.Map;

/**
 * The server tells each player their own angling ({@link AnglerProgress}): on joining, and after every catch; and the players
 * around a fish leaving the bait how big to keep drawing it; and every player the data packs' fish ({@link FishTraits}).
 */
public final class AnglerNetwork {
    private static final String VERSION = "3";

    private AnglerNetwork() {
    }

    public static void register(IEventBus modBus) {
        modBus.addListener((RegisterPayloadHandlersEvent event) -> event.registrar(VERSION)
                .playToClient(Sync.TYPE, Sync.CODEC, Sync::handle)
                .playToClient(FishSize.TYPE, FishSize.CODEC, FishSize::handle)
                .playToClient(FishWeights.TYPE, FishWeights.CODEC, FishWeights::handle));
    }

    /** The fish of the data packs, to one player on joining, to all after a reload. */
    public static void onDatapackSync(OnDatapackSyncEvent event) {
        if (event.getPlayer() == null) {
            // After a reload: the tables are new.
            FishTraits.readTables(event.getPlayerList().getServer());
        }
        FishWeights message = new FishWeights(FishTraits.all(), FishTraits.listed());
        event.getRelevantPlayers().forEach(player -> {
            if (player.connection.hasChannel(FishWeights.TYPE)) {
                PacketDistributor.sendToPlayer(player, message);
            }
        });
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

    /** The data packs' fish weights, and the kinds the journal lists for them, by item. */
    public record FishWeights(Map<Item, FishTraits.Weights> weights, Map<Item, FishTraits.Listing> listed)
            implements CustomPacketPayload {
        static final Type<FishWeights> TYPE = new Type<>(HandsOnFishing.id("angler_fish_weights"));
        static final StreamCodec<FriendlyByteBuf, FishWeights> CODEC = StreamCodec.of((buffer, message) -> write(message, buffer),
                FishWeights::read);

        @Override
        public Type<FishWeights> type() {
            return TYPE;
        }

        static void write(FishWeights message, FriendlyByteBuf buffer) {
            buffer.writeVarInt(message.weights.size());
            message.weights.forEach((kind, weights) -> {
                buffer.writeResourceLocation(BuiltInRegistries.ITEM.getKey(kind));
                weights.write(buffer);
            });
            buffer.writeVarInt(message.listed.size());
            message.listed.forEach((kind, listing) -> {
                buffer.writeResourceLocation(BuiltInRegistries.ITEM.getKey(kind));
                listing.write(buffer);
            });
        }

        static FishWeights read(FriendlyByteBuf buffer) {
            int size = buffer.readVarInt();
            Map<Item, FishTraits.Weights> weights = new HashMap<>();
            for (int i = 0; i < size; i++) {
                Item kind = BuiltInRegistries.ITEM.get(buffer.readResourceLocation());
                FishTraits.Weights read = FishTraits.Weights.read(buffer);
                if (kind != Items.AIR) {
                    weights.put(kind, read);
                }
            }
            int kinds = buffer.readVarInt();
            Map<Item, FishTraits.Listing> listed = new HashMap<>();
            for (int i = 0; i < kinds; i++) {
                Item kind = BuiltInRegistries.ITEM.get(buffer.readResourceLocation());
                FishTraits.Listing read = FishTraits.Listing.read(buffer);
                if (kind != Items.AIR) {
                    listed.put(kind, read);
                }
            }
            return new FishWeights(weights, listed);
        }

        static void handle(FishWeights message, IPayloadContext context) {
            context.enqueueWork(() -> FishTraits.setClient(message.weights, message.listed));
        }
    }
}
