package com.github.crittscott.somestacks.client;

import com.github.crittscott.somestacks.network.FabricNetworking;

import net.fabricmc.fabric.api.client.networking.v1.ClientLoginConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientLoginNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.network.chat.Component;

import java.util.concurrent.CompletableFuture;

/**
 * Fabric client receivers and the packet sender {@link ClientGestures} uses to send gesture state.
 */
public final class FabricClientNetworking {
    private static volatile boolean handshakeAccepted;

    private FabricClientNetworking() {}

    /**
     * Installs the gesture-state sender and the client receivers: the login handshake records
     * whether the server's protocol version matched, policy snapshots apply on the client thread,
     * and joining a server whose handshake did not match disconnects. Runs once from {@link
     * FabricClientSetup#onInitializeClient}.
     */
    public static void init() {
        ClientGestures.setSender(
                packet -> ClientPlayNetworking.send(new FabricNetworking.GestureState(packet)));

        ClientLoginConnectionEvents.INIT.register((handler, client) -> handshakeAccepted = false);
        ClientLoginConnectionEvents.DISCONNECT.register(
                (handler, client) -> handshakeAccepted = false);
        ClientLoginNetworking.registerGlobalReceiver(
                FabricNetworking.HANDSHAKE,
                (client, handler, buf, listenerAdder) -> {
                    handshakeAccepted = FabricNetworking.matchesProtocol(buf);
                    return CompletableFuture.completedFuture(FabricNetworking.protocolPayload());
                });
        // Fabric passes the client's current player, which the login-time snapshot can precede.
        ClientPlayNetworking.registerGlobalReceiver(
                FabricNetworking.ConfigSync.TYPE,
                (packet, player, responseSender) ->
                        ClientServerSettings.apply(packet.packet(), player));

        ClientPlayConnectionEvents.DISCONNECT.register(
                (handler, client) -> handshakeAccepted = false);
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            if (!handshakeAccepted) {
                handler.getConnection()
                        .disconnect(Component.translatable(FabricNetworking.MISSING_MOD_KEY));
            }
        });
    }
}
