package com.github.crittscott.somestacks.network;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerConfigurationNetworking;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

/**
 * Fabric payload registration and server receivers around the shared packet codecs and handlers.
 */
public final class FabricNetworking {
    private FabricNetworking() {}

    /**
     * Registers the configuration marker in both directions and every play payload. Runs from the
     * common initializer on the physical client and dedicated server before either side connects.
     */
    public static void registerPayloads() {
        PayloadTypeRegistry.serverboundConfiguration()
                .register(ProtocolPkt.TYPE, ProtocolPkt.STREAM_CODEC);
        PayloadTypeRegistry.clientboundConfiguration()
                .register(ProtocolPkt.TYPE, ProtocolPkt.STREAM_CODEC);
        PayloadTypeRegistry.serverboundPlay()
                .register(GestureStatePkt.TYPE, GestureStatePkt.STREAM_CODEC);

        PayloadTypeRegistry.clientboundPlay()
                .register(ConfigSyncPkt.TYPE, ConfigSyncPkt.STREAM_CODEC);
    }

    /**
     * Registers the server receivers: the configuration-phase protocol marker, whose presence the
     * common entry point checks before play, and the gesture-state payload, which Fabric hands to
     * {@link GestureStatePkt#handleServer} with its sender on the server thread.
     */
    public static void initServer() {
        ServerConfigurationNetworking.registerGlobalReceiver(
                ProtocolPkt.TYPE, (payload, context) -> {});
        ServerPlayNetworking.registerGlobalReceiver(
                GestureStatePkt.TYPE,
                (payload, context) -> GestureStatePkt.handleServer(payload, context.player()));
    }
}
