package com.pockyl.handson_fishing.hands;

import net.minecraft.network.Connection;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadHandler;
import net.neoforged.neoforge.network.registration.NetworkRegistry;
import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.angler.Release;
import com.pockyl.handson_fishing.tackle.HandRules;

import java.util.function.BiConsumer;
import java.util.function.Function;

/**
 * What a player with tracked hands (VR) tells the server that a use of the rod cannot say. Payloads of their own that either side may
 * lack or have in another version: such players still join, and their rod is worked by the buttons ({@link #present}). The
 * messages are wishes; what comes of them is decided in {@link HandRules} and {@link Release}, which trust no number in them.
 */
public final class HandsNetwork {
    /** In the payloads' ids: NeoForge refuses the login when an optional payload's versions differ, and one it does not know it lets be. */
    private static final String VERSION = "1";

    private HandsNetwork() {
    }

    public static void register(IEventBus modBus) {
        modBus.addListener((RegisterPayloadHandlersEvent event) -> event.registrar(VERSION).optional()
                .playToServer(Cast.TYPE, Cast.CODEC, act((message, player) -> HandRules.cast(player, message.yaw, message.power, message.start)))
                .playToServer(Lift.TYPE, Lift.CODEC, act((message, player) -> HandRules.lift(player)))
                .playToServer(HandWork.TYPE, HandWork.CODEC, act((message, player) -> HandRules.work(player, message.heading, message.share,
                        message.takes, message.tip)))
                .playToServer(Take.TYPE, Take.CODEC, act((message, player) -> HandRules.take(player)))
                .playToServer(LetGo.TYPE, LetGo.CODEC, act((message, player) -> Release.letGo(player, message.at))));
    }

    /** Whether the other end of {@code connection} has these very payloads. */
    public static boolean present(@Nullable Connection connection) {
        return connection != null && NetworkRegistry.hasChannel(connection, ConnectionProtocol.PLAY, Cast.TYPE.id());
    }

    /** From the client, one of the messages below; only to a server that is {@link #present}. */
    public static void send(CustomPacketPayload message) {
        PacketDistributor.sendToServer(message);
    }

    private static <M extends CustomPacketPayload> IPayloadHandler<M> act(BiConsumer<M, ServerPlayer> act) {
        return (message, context) -> context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                act.accept(message, player);
            }
        });
    }

    private static <M extends CustomPacketPayload> CustomPacketPayload.Type<M> type(String name) {
        return new CustomPacketPayload.Type<>(HandsOnFishing.id("hands_" + VERSION + "/" + name));
    }

    private static <M> StreamCodec<FriendlyByteBuf, M> codec(BiConsumer<M, FriendlyByteBuf> write, Function<FriendlyByteBuf, M> read) {
        return StreamCodec.of((buffer, message) -> write.accept(message, buffer), read::apply);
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
     * The rod was swung: the line flies toward {@code yaw} (degrees, as a look), {@code power} of the way this tackle can do (0 to 1),
     * from {@code start}: the drawn tip less the player's eyes ({@code getEyePosition}, not the headset), blocks.
     */
    public record Cast(float yaw, float power, Vec3 start) implements CustomPacketPayload {
        static final Type<Cast> TYPE = HandsNetwork.type("cast");
        static final StreamCodec<FriendlyByteBuf, Cast> CODEC = codec(Cast::write, Cast::read);

        @Override
        public Type<Cast> type() {
            return TYPE;
        }

        public static void write(Cast message, FriendlyByteBuf buffer) {
            buffer.writeFloat(message.yaw);
            buffer.writeFloat(message.power);
            writeVec(buffer, message.start);
        }

        public static Cast read(FriendlyByteBuf buffer) {
            return new Cast(number(buffer), number(buffer), readVec(buffer));
        }
    }

    /** The rod was lifted for a strike. */
    public record Lift() implements CustomPacketPayload {
        static final Type<Lift> TYPE = HandsNetwork.type("lift");
        static final StreamCodec<FriendlyByteBuf, Lift> CODEC = codec((message, buffer) -> {
        }, buffer -> new Lift());

        @Override
        public Type<Lift> type() {
            return TYPE;
        }
    }

    /**
     * The hands at work while the line is out, once a tick at most, and every fourth tick at least: the way
     * the rod is held over (degrees; only its change counts), how much of a held button the crank is worth, and whether the
     * catch is to wait for the hand that takes it off the hook. {@code tip}: the rod's tip less the player's eyes, blocks: the line hangs
     * from there. While it comes at all, the buttons work no line.
     */
    public record HandWork(float heading, float share, boolean takes, Vec3 tip) implements CustomPacketPayload {
        static final Type<HandWork> TYPE = HandsNetwork.type("work");
        static final StreamCodec<FriendlyByteBuf, HandWork> CODEC = codec(HandWork::write, HandWork::read);

        @Override
        public Type<HandWork> type() {
            return TYPE;
        }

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
    public record Take() implements CustomPacketPayload {
        static final Type<Take> TYPE = HandsNetwork.type("take");
        static final StreamCodec<FriendlyByteBuf, Take> CODEC = codec((message, buffer) -> {
        }, buffer -> new Take());

        @Override
        public Type<Take> type() {
            return TYPE;
        }
    }

    /**
     * The hand that took the catch opened over the water: {@code at} is where, less the player's eyes ({@code getEyePosition}),
     * blocks.
     */
    public record LetGo(Vec3 at) implements CustomPacketPayload {
        static final Type<LetGo> TYPE = HandsNetwork.type("let_go");
        static final StreamCodec<FriendlyByteBuf, LetGo> CODEC = codec(LetGo::write, LetGo::read);

        @Override
        public Type<LetGo> type() {
            return TYPE;
        }

        public static void write(LetGo message, FriendlyByteBuf buffer) {
            writeVec(buffer, message.at);
        }

        public static LetGo read(FriendlyByteBuf buffer) {
            return new LetGo(readVec(buffer));
        }
    }
}
