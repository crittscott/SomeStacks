package com.github.crittscott.somestacks.client;

import com.github.crittscott.somestacks.network.ConfigSyncPkt;
import com.github.crittscott.somestacks.network.ProtocolPkt;

import net.fabricmc.fabric.api.client.networking.v1.ClientConfigurationConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientConfigurationNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

/**
 * The client half of Fabric networking: the sender {@link ClientGestures} uses for gesture state,
 * the configuration-phase protocol check, and the config-snapshot receiver.
 */
public final class FabricClientNetworking {
    private FabricClientNetworking() {}

    /**
     * Installs the gesture-state sender, answers the configuration-phase protocol marker and
     * disconnects from a server that lacks it (naming the server's protocol when it runs another
     * version), and receives the config snapshot. Runs once from the client entry point.
     */
    public static void init() {
        ClientGestures.setSender(packet -> ClientPlayNetworking.send(packet));

        ClientConfigurationNetworking.registerGlobalReceiver(
                ProtocolPkt.TYPE, (payload, context) -> {});
        ClientConfigurationConnectionEvents.START.register((handler, client) -> {
            if (!ClientConfigurationNetworking.canSend(ProtocolPkt.TYPE)) {
                ClientConfigurationNetworking.getSender()
                        .disconnect(
                                ProtocolPkt.refusal(
                                        ClientConfigurationNetworking.getSendable(), true));
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(
                ConfigSyncPkt.TYPE,
                (payload, context) -> ClientServerSettings.apply(payload, context.player()));
    }
}
