package com.pockyl.handson_fishing.hands;

import net.minecraft.network.Connection;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.ConnectionData;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkHooks;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;
import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.angler.Release;
import com.pockyl.handson_fishing.tackle.HandRules;

import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * What a player with tracked hands (VR) tells the server that a use of the rod cannot say. A channel of its own that either side may
 * lack or have in another version: such players still join, and their rod is worked by the buttons ({@link #present}). The
 * messages are wishes; what comes of them is decided in {@link HandRules} and {@link Release}, which trust no number in them.
 */
public final class HandsNetwork {
    private static final String VERSION = "1";
    private static final ResourceLocation NAME = HandsOnFishing.id("hands");
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(NAME, () -> VERSION, version -> true, version -> true);

    private HandsNetwork() {
    }

    public static void register() {
        add(0, Cast.class, Cast::write, Cast::read,
                (message, player) -> HandRules.cast(player, message.yaw, message.pitch, message.strength, message.start));
        add(1, Lift.class, (message, buffer) -> {
        }, buffer -> new Lift(), (message, player) -> HandRules.lift(player));
        add(2, HandWork.class, HandWork::write, HandWork::read, (message, player) -> HandRules.work(player, message.heading, message.share,
                message.takes, message.tip));
        add(3, Take.class, (message, buffer) -> {
        }, buffer -> new Take(), (message, player) -> HandRules.take(player));
        add(4, LetGo.class, LetGo::write, LetGo::read, (message, player) -> Release.letGo(player, message.at));
    }

    /** Whether the other end of {@code connection} has this very channel. */
    public static boolean present(@Nullable Connection connection) {
        ConnectionData data = connection == null || connection.channel() == null ? null : NetworkHooks.getConnectionData(connection);
        return data != null && VERSION.equals(data.getChannels().get(NAME));
    }

    /** From the client, one of the messages below; only to a server that is {@link #present}. */
    public static void send(Object message) {
        CHANNEL.sendToServer(message);
    }

    private static <M> void add(int id, Class<M> type, BiConsumer<M, FriendlyByteBuf> write, Function<FriendlyByteBuf, M> read,
                                BiConsumer<M, ServerPlayer> act) {
        CHANNEL.registerMessage(id, type, write, read, (message, context) -> handle(message, context, act),
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
    }

    private static <M> void handle(M message, Supplier<NetworkEvent.Context> context, BiConsumer<M, ServerPlayer> act) {
        ServerPlayer player = context.get().getSender();
        if (player != null) {
            context.get().enqueueWork(() -> act.accept(message, player));
        }
        context.get().setPacketHandled(true);
    }

    /** A number of the message; none when it was cut short, which every rule ignores. */
    private static float number(FriendlyByteBuf buffer) {
        return buffer.isReadable(Float.BYTES) ? buffer.readFloat() : Float.NaN;
    }

    private static void writeVec(FriendlyByteBuf buffer, Vec3 vec) {
        buffer.writeFloat((float) vec.x);
        buffer.writeFloat((float) vec.y);
        buffer.writeFloat((float) vec.z);
    }

    private static Vec3 readVec(FriendlyByteBuf buffer) {
        return new Vec3(number(buffer), number(buffer), number(buffer));
    }

    /**
     * The rod was swung: the line flies toward {@code yaw} and {@code pitch} (degrees, as a look), {@code strength} times as fast as
     * a click's cast, from {@code start}: the drawn tip less the player's eyes ({@code getEyePosition}, not the headset), blocks.
     */
    public record Cast(float yaw, float pitch, float strength, Vec3 start) {
        public static void write(Cast message, FriendlyByteBuf buffer) {
            buffer.writeFloat(message.yaw);
            buffer.writeFloat(message.pitch);
            buffer.writeFloat(message.strength);
            writeVec(buffer, message.start);
        }

        public static Cast read(FriendlyByteBuf buffer) {
            return new Cast(number(buffer), number(buffer), number(buffer), readVec(buffer));
        }
    }

    /** The rod was lifted for a strike. */
    public record Lift() {
    }

    /**
     * The hands at work while the line is out, once a tick at most, and every fourth tick at least: the way
     * the rod is held over (degrees; only its change counts), how much of a held button the crank is worth, and whether the
     * catch is to wait for the hand that takes it off the hook. {@code tip}: the rod's tip less the player's eyes, blocks: the line hangs
     * from there. While it comes at all, the buttons work no line.
     */
    public record HandWork(float heading, float share, boolean takes, Vec3 tip) {
        public static void write(HandWork message, FriendlyByteBuf buffer) {
            buffer.writeFloat(message.heading);
            buffer.writeFloat(message.share);
            buffer.writeBoolean(message.takes);
            writeVec(buffer, message.tip);
        }

        public static HandWork read(FriendlyByteBuf buffer) {
            return new HandWork(number(buffer), number(buffer), buffer.isReadable() && buffer.readBoolean(), readVec(buffer));
        }
    }

    /** The free hand closed on the hanging catch. */
    public record Take() {
    }

    /**
     * The hand that took the catch opened over the water: {@code at} is where, less the player's eyes ({@code getEyePosition}),
     * blocks.
     */
    public record LetGo(Vec3 at) {
        public static void write(LetGo message, FriendlyByteBuf buffer) {
            writeVec(buffer, message.at);
        }

        public static LetGo read(FriendlyByteBuf buffer) {
            return new LetGo(readVec(buffer));
        }
    }
}
