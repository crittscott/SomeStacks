package com.github.crittscott.somestacks.network;

import com.github.crittscott.somestacks.SomeStacksCommon;
import com.github.crittscott.somestacks.client.ForgeClientNetworking;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.Optional;
import java.util.function.Supplier;

/**
 * The mod's single channel, the packet registrations on it, and their thread and side adapters.
 * Client and server must agree on the protocol version exactly, so both accept only their own, and
 * the mod is required on both sides.
 */
public final class ForgeNetworking {
    private static final int CONFIG_SYNC_ID = 1;
    private static final int GESTURE_STATE_ID = 0;
    private static final String PROTOCOL = String.valueOf(SomeStacksCommon.PROTOCOL_VERSION);

    /** The mod's channel. Declared after {@link #PROTOCOL}, which its builder reads. */
    // Retain the 1.20.1 identifier constructor; Forge's removal warning concerns porting to 1.21.
    @SuppressWarnings("removal")
    public static final SimpleChannel CHANNEL =
            NetworkRegistry.ChannelBuilder.named(
                            new ResourceLocation(SomeStacksCommon.MODID, "main"))
                    .networkProtocolVersion(() -> PROTOCOL)
                    .clientAcceptedVersions(PROTOCOL::equals)
                    .serverAcceptedVersions(PROTOCOL::equals)
                    .simpleChannel();

    private ForgeNetworking() {}

    /**
     * Applies a policy snapshot on the client thread; the client-only settings class is reached
     * only on a client.
     */
    // The handler runs within the enqueued task; its completion future carries nothing to observe.
    @SuppressWarnings("FutureReturnValueIgnored")
    private static void handleConfigSync(
            ConfigSyncPkt msg, Supplier<NetworkEvent.Context> context) {
        NetworkEvent.Context ctx = context.get();
        ctx.enqueueWork(() ->
                DistExecutor.unsafeRunWhenOn(
                        Dist.CLIENT, () -> () -> ForgeClientNetworking.applyServerSettings(msg)));
        ctx.setPacketHandled(true);
    }

    /** Records the sender's gesture state on the server thread. */
    // The handler runs within the enqueued task; its completion future carries nothing to observe.
    @SuppressWarnings("FutureReturnValueIgnored")
    private static void handleGestureState(
            GestureStatePkt msg, Supplier<NetworkEvent.Context> context) {
        NetworkEvent.Context ctx = context.get();
        ctx.enqueueWork(() -> {
            ServerPlayer sender = ctx.getSender();
            if (sender != null) {
                GestureStatePkt.handleServer(msg, sender);
            }
        });
        ctx.setPacketHandled(true);
    }

    /** Registers both messages on {@link #CHANNEL}; runs once from the mod constructor. */
    public static void init() {
        Optional<NetworkDirection> toServer = Optional.of(NetworkDirection.PLAY_TO_SERVER);
        Optional<NetworkDirection> toClient = Optional.of(NetworkDirection.PLAY_TO_CLIENT);

        CHANNEL.registerMessage(
                GESTURE_STATE_ID,
                GestureStatePkt.class,
                GestureStatePkt::encode,
                GestureStatePkt::decode,
                ForgeNetworking::handleGestureState,
                toServer);
        CHANNEL.registerMessage(
                CONFIG_SYNC_ID,
                ConfigSyncPkt.class,
                ConfigSyncPkt::encode,
                ConfigSyncPkt::decode,
                ForgeNetworking::handleConfigSync,
                toClient);
    }
}
