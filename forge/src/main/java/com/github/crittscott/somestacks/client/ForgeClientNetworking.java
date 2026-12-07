package com.github.crittscott.somestacks.client;

import com.github.crittscott.somestacks.network.ConfigSyncPkt;
import com.github.crittscott.somestacks.network.ForgeNetworking;

import net.minecraft.client.Minecraft;
import net.minecraftforge.network.PacketDistributor;

/**
 * The client half of Forge networking: the sender {@link ClientGestures} uses for gesture state,
 * and installation of received server policy.
 */
public final class ForgeClientNetworking {
    private ForgeClientNetworking() {}

    /**
     * Routes the shared gesture-state sender through {@link ForgeNetworking#CHANNEL}. Runs once
     * from {@link ForgeClientSetup#init}.
     */
    public static void init() {
        ClientGestures.setSender(
                payload -> ForgeNetworking.CHANNEL.send(payload, PacketDistributor.SERVER.noArg()));
    }

    /**
     * Installs a received server policy snapshot for the local player. The packet handler that
     * calls this also loads on a dedicated server, and passing {@code
     * Minecraft.getInstance().player} as a {@code Player} makes the verifier load {@code
     * LocalPlayer} to check the widening, so that call lives in this client-only class.
     *
     * @param packet the decoded server policy snapshot
     */
    public static void applyServerSettings(ConfigSyncPkt packet) {
        ClientServerSettings.apply(packet, Minecraft.getInstance().player);
    }
}
