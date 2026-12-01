package com.pockyl.handson_fishing.angler;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import com.pockyl.handson_fishing.HandsOnFishing;

import java.util.Optional;
import java.util.function.Supplier;

/**
 * The server tells each player their own angling ({@link AnglerProgress}): on joining, and after every catch; and the players
 * around a fish leaving the bait how big to keep drawing it.
 */
public final class AnglerNetwork {
    private static final String VERSION = "1";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(HandsOnFishing.id("angler"), () -> VERSION,
            VERSION::equals, VERSION::equals);

    private AnglerNetwork() {
    }

    public static void register() {
        CHANNEL.registerMessage(0, Sync.class, Sync::write, Sync::read, Sync::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(1, FishSize.class, FishSize::write, FishSize::read, FishSize::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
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
}
