package com.github.crittscott.somestacks.client;

import com.github.crittscott.somestacks.network.ConfigSyncPkt;
import com.github.crittscott.somestacks.network.ForgeNetworking;

import net.minecraft.client.Minecraft;

/**
 * The client half of Forge networking: the packet sender {@link ClientGestures} uses to send
 * gesture state, and installation of received server policy.
 */
public final class ForgeClientNetworking {
    private ForgeClientNetworking() {}

    /**
     * Installs a received server policy snapshot on the client thread, for whichever local player
     * exists at that moment. The packet handler that calls this also loads on a dedicated server,
     * so the client-only player lookup lives here, behind its {@code Dist.CLIENT} guard.
     *
     * @param packet the decoded server policy snapshot to install
     */
    public static void applyServerSettings(ConfigSyncPkt packet) {
        ClientServerSettings.apply(packet, Minecraft.getInstance().player);
    }

    /**
     * Routes the shared gesture-state sender through the Forge channel; requires the channel. Runs
     * once from {@link ForgeClientSetup#init}.
     */
    public static void init() {
        ClientGestures.setSender(ForgeNetworking.CHANNEL::sendToServer);
    }
}
