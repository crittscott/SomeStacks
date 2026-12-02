package com.github.crittscott.somestacks.network;

import com.github.crittscott.somestacks.PlatformServices;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** Delivery of the client policy snapshot through the platform backend. */
public final class ConfigSyncNetwork {
    private ConfigSyncNetwork() {}

    /**
     * Sends the snapshot to one player through the loader's network backend.
     *
     * @param player the connected player to receive the snapshot
     * @param snapshot the client policy snapshot to send
     */
    public static void syncPlayer(ServerPlayer player, ConfigSyncPkt snapshot) {
        PlatformServices.sendConfig(player, snapshot);
    }

    /**
     * Broadcasts the snapshot once to all connected players; returns the connected player count.
     *
     * @param server the server whose connected players receive the snapshot
     * @param snapshot the client policy snapshot to send
     * @return the number of players connected when the snapshot was sent
     */
    public static int syncAllPlayers(MinecraftServer server, ConfigSyncPkt snapshot) {
        PlatformServices.broadcastConfig(server, snapshot);
        return server.getPlayerList().getPlayerCount();
    }
}
