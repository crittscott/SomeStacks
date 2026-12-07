package com.github.crittscott.somestacks.network;

import com.github.crittscott.somestacks.SomeStacksCommon;
import com.github.crittscott.somestacks.client.ForgeClientNetworking;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.network.CustomPayloadEvent;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.Channel;
import net.minecraftforge.network.ChannelBuilder;
import net.minecraftforge.network.NetworkProtocol;
import net.minecraftforge.network.SimpleChannel;

/**
 * The mod's single channel, the payload registrations on it, and their handlers. Client and server
 * must agree on the protocol version exactly, so both accept only their own, and the mod is
 * required on both sides.
 *
 * <p>Registration order is positional per direction. Adding a payload anywhere but the end of its
 * {@code serverbound}/{@code clientbound} block renumbers the ones after it, which is a protocol
 * change.
 *
 * <p>Handlers are registered through {@code addMain}, so the channel already runs each one on the
 * receiving side's main thread and marks the packet handled; they only unwrap the sender and
 * dispatch. Client-only work stays behind {@link DistExecutor} in {@link ForgeClientNetworking}, so
 * a dedicated server never loads a client class.
 */
public final class ForgeNetworking {
    /** The mod's network channel, carrying gesture state to the server and config to clients. */
    public static final SimpleChannel CHANNEL =
            ChannelBuilder.named(Identifier.fromNamespaceAndPath(SomeStacksCommon.MODID, "main"))
                    .networkProtocolVersion(SomeStacksCommon.PROTOCOL_VERSION)
                    .clientAcceptedVersions(
                            Channel.VersionTest.exact(SomeStacksCommon.PROTOCOL_VERSION))
                    .serverAcceptedVersions(
                            Channel.VersionTest.exact(SomeStacksCommon.PROTOCOL_VERSION))
                    .simpleChannel();

    private static final StreamCodec<RegistryFriendlyByteBuf, GestureStatePkt> GESTURE_STATE_CODEC =
            StreamCodec.of(
                    GestureStatePkt.STREAM_CODEC::encode, GestureStatePkt.STREAM_CODEC::decode);

    private ForgeNetworking() {}

    /**
     * Registers the gesture-state payload to the server and the config snapshot to the client on
     * {@link #CHANNEL}. Runs once from the mod constructor, on both physical sides.
     */
    public static void init() {
        CHANNEL.protocol(NetworkProtocol.PLAY)
                .serverbound()
                .addMain(
                        GestureStatePkt.class,
                        GESTURE_STATE_CODEC,
                        ForgeNetworking::handleGestureState)
                .clientbound()
                .addMain(
                        ConfigSyncPkt.class,
                        ConfigSyncPkt.STREAM_CODEC,
                        ForgeNetworking::handleClient)
                .build();
    }

    // Registered serverbound only, so the context always carries the sending player.
    @SuppressWarnings("NullAway")
    private static void handleGestureState(GestureStatePkt msg, CustomPayloadEvent.Context ctx) {
        GestureStatePkt.handleServer(msg, ctx.getSender());
    }

    // Forge 61 still offers DistExecutor for this side-gated dispatch, which keeps the client
    // apply path unloaded on a dedicated server.
    @SuppressWarnings("removal")
    private static void handleClient(ConfigSyncPkt msg, CustomPayloadEvent.Context ctx) {
        DistExecutor.unsafeRunWhenOn(
                Dist.CLIENT, () -> () -> ForgeClientNetworking.applyServerSettings(msg));
    }
}
