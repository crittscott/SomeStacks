package com.github.crittscott.somestacks.client;

import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The client half of NeoForge networking: the sender {@link ClientGestures} uses for gesture state.
 */
public final class NeoForgeClientNetworking {
    private NeoForgeClientNetworking() {}

    /**
     * Routes the shared gesture-state sender to the server. Runs once from {@link
     * NeoForgeClientSetup#init}.
     */
    public static void init() {
        ClientGestures.setSender(packet -> PacketDistributor.sendToServer(packet));
    }
}
