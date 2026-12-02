package com.github.crittscott.somestacks.network;

import com.github.crittscott.somestacks.PlatformServices;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** Delivery of the client policy snapshot through the platform backend. */
public final class ConfigSyncNetwork {
    private ConfigSyncNetwork() {}

    /**
     * Sends the snapshot to one player.
     *
     * @param player the connected player that receives the snapshot
     * @param snapshot the client policy to send
     */
    public static void syncPlayer(ServerPlayer player, ConfigSyncPkt snapshot) {
        PlatformServices.sendConfig(player, snapshot);
    }

    /**
     * Hands the snapshot to the loader once for all connected players, and returns the connected
     * player count. Fabric broadcasts it; on NeoForge the call does nothing, because clients build
     * the snapshot from the synced server config.
     *
     * @param server the server whose connected players the snapshot is for
     * @param snapshot the client policy to send
     * @return the number of players connected to the server
     */
    public static int syncAllPlayers(MinecraftServer server, ConfigSyncPkt snapshot) {
        PlatformServices.broadcastConfig(server, snapshot);
        return server.getPlayerList().getPlayerCount();
    }
}
