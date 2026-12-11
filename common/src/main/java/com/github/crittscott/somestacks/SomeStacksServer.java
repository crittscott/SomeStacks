package com.github.crittscott.somestacks;

import com.github.crittscott.somestacks.block.StackDataMigration;
import com.github.crittscott.somestacks.command.RenderGalleryGenerator;
import com.github.crittscott.somestacks.command.SsCommand;
import com.github.crittscott.somestacks.network.ConfigSyncPkt;
import com.github.crittscott.somestacks.server.ServerGestureState;
import com.github.crittscott.somestacks.server.StackInteractions;
import com.mojang.brigadier.CommandDispatcher;

import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.UUID;

import javax.annotation.Nullable;

/** Loader-neutral server lifecycle operations called by each loader's native event adapters. */
public final class SomeStacksServer {
    private SomeStacksServer() {}

    @Nullable private static ServerConfig.Settings publishedPolicy;
    @Nullable private static ConfigSyncPkt clientSnapshot;
    @Nullable private static volatile MinecraftServer runningServer;

    /** What made a policy current, as the policy log line reports it. */
    public enum PolicyCause {
        /**
         * A {@code /ss deny} or {@code /ss gen} edit changed the policy, whether or not it was
         * saved.
         */
        CHANGED("changed"),

        /** The start-up load could not apply the world's policy, so the defaults are active. */
        DEFAULTED("left at defaults"),

        /** The start-up load applied the world's policy. */
        LOADED("loaded"),

        /** {@code /ss reload} or a loader config event reread the policy. */
        RELOADED("reloaded");

        private final String label;

        PolicyCause(String label) {
            this.label = label;
        }
    }

    /**
     * Starts session accounting, loads world policy, then builds the login snapshot. Loader
     * backends and networking must be installed before this server-thread callback, which runs
     * before world loading and player joins.
     *
     * @param server the server that is starting, whose world holds the policy files
     */
    public static synchronized void onServerStarting(MinecraftServer server) {
        runningServer = server;
        StackDataMigration.beginSession();
        PolicyCause cause =
                ServerConfig.loadFor(server) ? PolicyCause.LOADED : PolicyCause.DEFAULTED;
        ServerConfigMigration.reportRetainedIngots(server);
        publishedPolicy = ServerConfig.settings();
        clientSnapshot = ConfigSyncPkt.fromSettings(publishedPolicy);
        logPolicy(cause);
    }

    /**
     * Releases the session's server, policy record, queued galleries and diagnostics after world
     * activity ends, so a later config file event does not reload or resync a stopped server.
     */
    public static synchronized void onServerStopped() {
        runningServer = null;
        publishedPolicy = null;
        clientSnapshot = null;
        RenderGalleryGenerator.onServerStopped();
        StackDataMigration.endSession();
    }

    /**
     * Reapplies policy after the loader loaded or reloaded the mod's native config file, from
     * whichever thread reports it. While a server runs, the reload and client resync run on its
     * server thread, provided that server is still the running one by then; with no server running,
     * the next start reads the file anyway.
     */
    public static void onConfigFileChanged() {
        MinecraftServer server = runningServer;
        if (server == null) return;
        server.execute(() -> {
            // The server captured here must still be the running one; identity is the
            // meaning.
            @SuppressWarnings("ReferenceEquality")
            boolean stillRunning = runningServer == server;
            if (stillRunning) reloadPolicy(server);
        });
    }

    /**
     * Rereads policy on the server thread and publishes it. Returns the number of players re-sent
     * client settings (0 when no client-facing value changed), or -1 when the policy file could not
     * be read or the policy is rejected.
     *
     * @param server the running server whose policy is reread
     * @return the number of connected players sent the new client snapshot, 0 when no client-facing
     *     value changed, or -1 when the policy file could not be read or the reread policy is
     *     rejected
     */
    public static int reloadPolicy(MinecraftServer server) {
        if (!ServerConfig.reload()) return -1;
        return publishPolicy(server, PolicyCause.RELOADED);
    }

    /**
     * Publishes policy changes from file reloads and persisted command edits exactly once, and logs
     * a changed policy with its cause. When gallery access changed, every player's command tree is
     * re-sent.
     *
     * @param server the running server whose players receive command trees and the client snapshot
     * @param cause what made the policy current: {@link PolicyCause#RELOADED} or {@link
     *     PolicyCause#CHANGED}
     * @return the number of players re-sent client settings; 0 when the policy is unchanged or no
     *     client-facing value changed
     */
    // Reloads and command edits run while a server is up, after onServerStarting set
    // publishedPolicy and before onServerStopped clears it.
    @SuppressWarnings("NullAway")
    public static int publishPolicy(MinecraftServer server, PolicyCause cause) {
        ServerConfig.Settings previous = publishedPolicy;
        ServerConfig.Settings current = ServerConfig.settings();
        if (current.equals(previous)) return 0;
        publishedPolicy = current;
        if (previous.galleryEnabled() != current.galleryEnabled()
                || previous.galleryPermissionLevel() != current.galleryPermissionLevel()) {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                server.getCommands().sendCommands(player);
            }
        }
        ConfigSyncPkt next = ConfigSyncPkt.fromSettings(current);
        int synced = 0;
        if (!next.equals(clientSnapshot)) {
            clientSnapshot = next;
            PlatformServices.broadcastConfig(server, next);
            synced = server.getPlayerList().getPlayerCount();
        }
        logPolicy(cause);
        return synced;
    }

    /**
     * Records the stack types, run height, gallery access and pacing policy now enforces, and the
     * deny lists in full, since they are what makes an item refuse to stack, labeled with what made
     * the policy current.
     */
    private static void logPolicy(PolicyCause cause) {
        ServerConfig.Settings settings = ServerConfig.settings();
        SomeStacksCommon.LOGGER.info(
                "Server policy {}: Storage {}, Singles {}, Bar {}, maximum run height {}, "
                        + "galleries {} at permission {}, {} placements per tick, "
                        + "disabled mods: {}, disabled items: {}",
                cause.label,
                enabledLabel(settings.enableStorageStackBlock()),
                enabledLabel(settings.enableSinglesStackBlock()),
                enabledLabel(settings.enableBarStackBlock()),
                settings.maxPileHeight(),
                enabledLabel(settings.galleryEnabled()),
                settings.galleryPermissionLevel(),
                settings.renderGalleryPlacementsPerTick(),
                describe(settings.disableMods()),
                describe(settings.disableItems()));
    }

    private static String enabledLabel(boolean enabled) {
        return enabled ? "enabled" : "disabled";
    }

    /** A list's entries sorted and comma-separated, or "none". */
    private static String describe(List<String> entries) {
        return entries.isEmpty() ? "none" : String.join(", ", entries.stream().sorted().toList());
    }

    /**
     * Sends the startup/reload snapshot on the server thread after play networking is ready.
     *
     * @param player the player who just joined
     */
    // Players join only after onServerStarting built clientSnapshot and before onServerStopped.
    @SuppressWarnings("NullAway")
    public static void onPlayerJoined(ServerPlayer player) {
        PlatformServices.sendConfig(player, clientSnapshot);
    }

    /**
     * Clears gesture and sound state when this player disconnects, before a later reconnect.
     *
     * @param playerId the UUID of the player who disconnected
     */
    public static void onPlayerLeft(UUID playerId) {
        ServerGestureState.clear(playerId);
        StackInteractions.clearRotationSoundPacing(playerId);
    }

    /** Advances queued gallery work once at the end of each server tick. */
    public static void onServerTickEnd() {
        RenderGalleryGenerator.onServerTick();
    }

    /**
     * Registers server commands with the loader's dispatcher and current registry context.
     *
     * @param dispatcher the loader's server command dispatcher to register into
     * @param buildContext the registry context for command arguments that look up registries
     */
    public static void registerCommands(
            CommandDispatcher<CommandSourceStack> dispatcher, CommandBuildContext buildContext) {
        SsCommand.register(dispatcher, buildContext);
    }
}
