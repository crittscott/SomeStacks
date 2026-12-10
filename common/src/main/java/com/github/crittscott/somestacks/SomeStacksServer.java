package com.github.crittscott.somestacks;

import com.github.crittscott.somestacks.block.StackBlockEntity;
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
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import javax.annotation.Nullable;

/** Loader-neutral server lifecycle operations called by each loader's native event adapters. */
public final class SomeStacksServer {
    private SomeStacksServer() {}

    @Nullable private static ServerConfig.Settings publishedPolicy;
    @Nullable private static ConfigSyncPkt clientSnapshot;
    @Nullable private static volatile MinecraftServer runningServer;
    private static final Set<StackBlockEntity> pendingBlockMigrations =
            ConcurrentHashMap.newKeySet();

    /** What made a policy current, as the policy log line reports it. */
    public enum PolicyCause {
        /** A {@code /ss deny} or {@code /ss gen} edit changed and saved the policy. */
        CHANGED("Changed"),

        /** The start-up load could not apply the world's policy, so the defaults are active. */
        DEFAULTED("Using default"),

        /** The start-up load applied the world's policy. */
        LOADED("Loaded"),

        /** {@code /ss reload} or a loader config event reread the policy. */
        RELOADED("Reloaded");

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
     * @param server the starting server
     */
    public static synchronized void onServerStarting(MinecraftServer server) {
        runningServer = server;
        pendingBlockMigrations.clear();
        StackDataMigration.beginSession();
        PolicyCause cause =
                ServerConfig.loadFor(server) ? PolicyCause.LOADED : PolicyCause.DEFAULTED;
        publishedPolicy = ServerConfig.settings();
        clientSnapshot = ConfigSyncPkt.fromSettings(publishedPolicy);
        logPolicy(cause);
    }

    /**
     * Records the enabled stack types, run height limit, gallery access and pacing, and the deny
     * lists in full, since they are what makes an item refuse to stack, labeled with what made the
     * policy current.
     */
    private static void logPolicy(PolicyCause cause) {
        ServerConfig.Settings policy = ServerConfig.settings();
        SomeStacksCommon.LOGGER.info(
                "{} server policy: Storage {}, Singles {}, Bar {}; maximum run height {}; galleries {} at permission {}, {} placements per tick; disabled mods: {}; disabled items: {}",
                cause.label,
                enabledLabel(policy.enableStorageStackBlock()),
                enabledLabel(policy.enableSinglesStackBlock()),
                enabledLabel(policy.enableBarStackBlock()),
                policy.maxPileHeight(),
                enabledLabel(policy.galleryEnabled()),
                policy.galleryPermissionLevel(),
                policy.renderGalleryPlacementsPerTick(),
                describe(policy.disableMods()),
                describe(policy.disableItems()));
    }

    private static String enabledLabel(boolean enabled) {
        return enabled ? "enabled" : "disabled";
    }

    /** A list's entries sorted and comma-separated, or "none". */
    private static String describe(List<String> entries) {
        return entries.isEmpty() ? "none" : String.join(", ", entries.stream().sorted().toList());
    }

    /**
     * Releases the session's server, policy record, queued galleries and diagnostics after world
     * activity ends, so a later config file event does not reload or resync a stopped server.
     */
    public static synchronized void onServerStopped() {
        runningServer = null;
        publishedPolicy = null;
        clientSnapshot = null;
        pendingBlockMigrations.clear();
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
     * @param server the running server whose players receive any change
     * @return the number of players re-sent client settings, or -1 when the policy file could not
     *     be read or the reloaded policy was rejected, and the previous policy stays active
     */
    public static int reloadPolicy(MinecraftServer server) {
        if (!ServerConfig.reload()) return -1;
        return publishPolicy(server, PolicyCause.RELOADED);
    }

    /**
     * Publishes policy changes from file reloads and persisted command edits exactly once. When
     * gallery access changed, every player's command tree is re-sent; when a client-facing value
     * changed, every player is re-sent client settings. A changed policy is logged with its cause.
     *
     * @param server the running server whose players receive any change
     * @param cause what made the policy current: {@link PolicyCause#RELOADED} or {@link
     *     PolicyCause#CHANGED}
     * @return the number of players re-sent client settings; 0 when the policy or its client-facing
     *     values are unchanged
     */
    // Reloads and command edits run while a world is up, after onServerStarting set the policy.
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
     * Sends the startup/reload snapshot on the server thread after play networking is ready.
     *
     * @param player the player who joined
     */
    // Players join only after onServerStarting built the snapshot and before onServerStopped.
    @SuppressWarnings("NullAway")
    public static void onPlayerJoined(ServerPlayer player) {
        PlatformServices.sendConfig(player, clientSnapshot);
    }

    /**
     * Clears gesture and sound state when this player disconnects, before a later reconnect.
     *
     * @param playerId the disconnecting player's UUID
     */
    public static void onPlayerLeft(UUID playerId) {
        ServerGestureState.clear(playerId);
        StackInteractions.clearRotationSoundPacing(playerId);
    }

    /**
     * Defers migration publication until the block entity's chunk is attached.
     *
     * @param blockEntity the migrated stack to finish at the end of a later server tick
     */
    public static void queueBlockMigration(StackBlockEntity blockEntity) {
        pendingBlockMigrations.add(blockEntity);
    }

    /** Finishes queued chunk migrations and advances gallery work at the end of a server tick. */
    public static void onServerTickEnd() {
        pendingBlockMigrations.removeIf(StackBlockEntity::finishPendingMigration);
        RenderGalleryGenerator.onServerTick();
    }

    /**
     * Registers server commands with the loader's dispatcher and current registry context.
     *
     * @param dispatcher the dispatcher the commands are added to
     * @param buildContext the registry context command arguments resolve against
     */
    public static void registerCommands(
            CommandDispatcher<CommandSourceStack> dispatcher, CommandBuildContext buildContext) {
        SsCommand.register(dispatcher, buildContext);
    }
}
