package com.pockyl.handson_fishing.angler;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraftforge.event.OnDatapackSyncEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import com.pockyl.handson_fishing.HandsOnFishing;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * The server tells each player their own angling ({@link AnglerProgress}): on joining, and after every catch; and the players
 * around a fish leaving the bait how big to keep drawing it; and every player the data packs' fish ({@link FishTraits}).
 */
public final class AnglerNetwork {
    private static final String VERSION = "3";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(HandsOnFishing.id("angler"), () -> VERSION,
            VERSION::equals, VERSION::equals);

    private AnglerNetwork() {
    }

    public static void register() {
        CHANNEL.registerMessage(0, Sync.class, Sync::write, Sync::read, Sync::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(1, FishSize.class, FishSize::write, FishSize::read, FishSize::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(2, FishWeights.class, FishWeights::write, FishWeights::read, FishWeights::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    /** The fish of the data packs, to one player on joining, to all after a reload. */
    public static void onDatapackSync(OnDatapackSyncEvent event) {
        if (event.getPlayer() == null) {
            // After a reload: the tables are new.
            FishTraits.readTables(event.getPlayerList().getServer());
        }
        FishWeights message = new FishWeights(FishTraits.all(), FishTraits.listed());
        if (event.getPlayer() != null) {
            CHANNEL.send(PacketDistributor.PLAYER.with(event::getPlayer), message);
        } else {
            CHANNEL.send(PacketDistributor.ALL.noArg(), message);
        }
    }

    public static void sync(ServerPlayer player) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new Sync(AnglerProgress.of(player).data().copy()));
    }

    /** The players who see {@code fish} keep drawing it at {@code scale} for {@code ticks}: it swims off with no line to say so. */
    public static void fishSize(Entity fish, float scale, int ticks) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY.with(() -> fish), new FishSize(fish.getId(), scale, ticks));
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
    public record FishSize(int id, float scale, int ticks) {
        static void write(FishSize message, FriendlyByteBuf buffer) {
            buffer.writeVarInt(message.id);
            buffer.writeFloat(message.scale);
            buffer.writeVarInt(message.ticks);
        }

        static FishSize read(FriendlyByteBuf buffer) {
            return new FishSize(buffer.readVarInt(), buffer.readFloat(), buffer.readVarInt());
        }

        static void handle(FishSize message, Supplier<NetworkEvent.Context> context) {
            context.get().enqueueWork(() -> FishSizes.hold(message.id, message.scale, message.ticks));
            context.get().setPacketHandled(true);
        }
    }

    /** The player's whole record. */
    public record Sync(CompoundTag data) {
        static void write(Sync message, FriendlyByteBuf buffer) {
            buffer.writeNbt(message.data);
        }

        static Sync read(FriendlyByteBuf buffer) {
            CompoundTag data = buffer.readNbt();
            return new Sync(data == null ? new CompoundTag() : data);
        }

        static void handle(Sync message, Supplier<NetworkEvent.Context> context) {
            context.get().enqueueWork(() -> AnglerProgress.setClient(message.data));
            context.get().setPacketHandled(true);
        }
    }

    /** The data packs' fish weights, and the kinds the journal lists for them, by item. */
    public record FishWeights(Map<Item, FishTraits.Weights> weights, Map<Item, FishTraits.Listing> listed) {
        static void write(FishWeights message, FriendlyByteBuf buffer) {
            buffer.writeVarInt(message.weights.size());
            message.weights.forEach((kind, weights) -> {
                buffer.writeId(BuiltInRegistries.ITEM, kind);
                weights.write(buffer);
            });
            buffer.writeVarInt(message.listed.size());
            message.listed.forEach((kind, listing) -> {
                buffer.writeId(BuiltInRegistries.ITEM, kind);
                listing.write(buffer);
            });
        }

        static FishWeights read(FriendlyByteBuf buffer) {
            int size = buffer.readVarInt();
            Map<Item, FishTraits.Weights> weights = new HashMap<>();
            for (int i = 0; i < size; i++) {
                Item kind = buffer.readById(BuiltInRegistries.ITEM);
                FishTraits.Weights read = FishTraits.Weights.read(buffer);
                if (kind != null) {
                    weights.put(kind, read);
                }
            }
            int kinds = buffer.readVarInt();
            Map<Item, FishTraits.Listing> listed = new HashMap<>();
            for (int i = 0; i < kinds; i++) {
                Item kind = buffer.readById(BuiltInRegistries.ITEM);
                FishTraits.Listing read = FishTraits.Listing.read(buffer);
                if (kind != null) {
                    listed.put(kind, read);
                }
            }
            return new FishWeights(weights, listed);
        }

        static void handle(FishWeights message, Supplier<NetworkEvent.Context> context) {
            context.get().enqueueWork(() -> FishTraits.setClient(message.weights, message.listed));
            context.get().setPacketHandled(true);
        }
    }
}
