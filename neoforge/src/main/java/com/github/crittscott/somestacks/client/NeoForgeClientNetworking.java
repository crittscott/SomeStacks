package com.github.crittscott.somestacks.client;

import com.github.crittscott.somestacks.network.NeoForgeNetworking;

import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/**
 * The client half of NeoForge networking: the sender {@link ClientGestures} uses for gesture state,
 * and the receiver that installs received server policy.
 */
public final class NeoForgeClientNetworking {
    private NeoForgeClientNetworking() {}

    /**
     * Installs the config-snapshot receiver and routes the shared gesture-state sender to the
     * server. Runs once from {@link NeoForgeClientSetup#init}.
     */
    public static void init() {
        NeoForgeNetworking.setClientReceiver(ClientServerSettings::apply);
        ClientGestures.setSender(packet -> ClientPacketDistributor.sendToServer(packet));
    }
}
