package com.github.crittscott.somestacks;

import com.github.crittscott.somestacks.network.ConfigSyncPkt;
import com.github.crittscott.somestacks.server.EditAuthority;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.nio.file.Path;
import java.util.List;

/** The active loader's paths, networking, and world-edit services. */
public final class PlatformServices {
    /** The version {@link #modVersion} reports for a namespace that is not loaded. */
    public static final String UNKNOWN_VERSION = "unknown";

    /** All required services supplied together by the selected loader. */
    public interface Backend {
        /**
         * Sends one packet object to every connected player through the loader's broadcast, or does
         * nothing on a loader that delivers policy through its own config sync.
         *
         * @param server the running server whose players receive the packet
         * @param packet the config packet to send
         */
        void broadcastConfig(MinecraftServer server, ConfigSyncPkt packet);

        /**
         * The game's config directory.
         *
         * @return the loader's config directory path
         */
        Path configFolder();

        /**
         * The loaded version of the mod with this namespace, or {@link
         * PlatformServices#UNKNOWN_VERSION} when none is loaded.
         *
         * @param namespace the mod id to look up
         * @return the mod's version string, or {@link PlatformServices#UNKNOWN_VERSION}
         */
        String modVersion(String namespace);

        /**
         * Sends one config packet to one player on the loader's play channel, or does nothing on a
         * loader that delivers policy through its own config sync.
         *
         * @param player the player who receives the packet
         * @param packet the config packet to send
         */
        void sendConfig(ServerPlayer player, ConfigSyncPkt packet);

        /**
         * The loader's placement, removal, and protection queries for world edits.
         *
         * @return the loader's edit authority
         */
        EditAuthority editAuthority();
    }

    // Set by each loader entry point's install call before any accessor can run.
    @SuppressWarnings("NullAway.Init")
    private static Backend backend;

    private PlatformServices() {}

    /**
     * Installs the loader's backend; each loader entry point calls this once, before common client
     * or world logic can run.
     *
     * @param implementation the loader's backend
     */
    public static void install(Backend implementation) {
        backend = implementation;
    }

    /**
     * Sends one config packet to every connected player as a single broadcast, or does nothing on a
     * loader that delivers policy through its own config sync.
     *
     * @param server the running server whose players receive the packet
     * @param packet the config packet to send
     */
    public static void broadcastConfig(MinecraftServer server, ConfigSyncPkt packet) {
        backend.broadcastConfig(server, packet);
    }

    /**
     * The game's config directory.
     *
     * @return the loader's config directory path
     */
    public static Path configFolder() {
        return backend.configFolder();
    }

    /**
     * This mod's directory beneath the game's config directory.
     *
     * @return the {@code somestacks} subdirectory of the config directory; it may not exist yet
     */
    public static Path modConfigFolder() {
        return configFolder().resolve(SomeStacksCommon.MODID);
    }

    /**
     * Logs that the loader entry point finished, with the mod version and network protocol, and the
     * protection mods the edit authority queries directly. Call once, last in the entry point.
     *
     * @param loader the loader's display name for the log line
     */
    public static void logStartup(String loader) {
        SomeStacksCommon.LOGGER.info(
                "Some Stacks v{} initialized for {} (network protocol {})",
                modVersion(SomeStacksCommon.MODID),
                loader,
                SomeStacksCommon.PROTOCOL_VERSION);
        List<String> integrations = editAuthority().detectedIntegrations();
        SomeStacksCommon.LOGGER.info(
                "Protection mods queried directly for stack edits: {}",
                integrations.isEmpty() ? "none detected" : String.join(", ", integrations));
    }

    /**
     * The installed version of the namespace, or {@link #UNKNOWN_VERSION} when it is not loaded.
     *
     * @param namespace the mod id to look up
     * @return the mod's version string, or {@link #UNKNOWN_VERSION}
     */
    public static String modVersion(String namespace) {
        return backend.modVersion(namespace);
    }

    /**
     * Sends one config packet to one player, or does nothing on a loader that delivers policy
     * through its own config sync.
     *
     * @param player the player who receives the packet
     * @param packet the config packet to send
     */
    public static void sendConfig(ServerPlayer player, ConfigSyncPkt packet) {
        backend.sendConfig(player, packet);
    }

    /**
     * The installed loader's world-edit authority.
     *
     * @return the edit authority the installed backend supplies
     */
    public static EditAuthority editAuthority() {
        return backend.editAuthority();
    }
}
