package com.github.crittscott.somestacks;

import com.github.crittscott.somestacks.command.RenderGalleryGenerator;
import com.github.crittscott.somestacks.network.ConfigSyncPkt;
import com.github.crittscott.somestacks.server.ServerGestureState;
import com.github.crittscott.somestacks.server.StackInteractions;
import com.github.crittscott.somestacks.util.StackItemStorage;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Shared server-session policy, login synchronization, and cleanup, accessed on the server thread.
 */
public final class ServerLifecycle {
    private static final Set<SavedItemLocation> reportedSavedItems = new HashSet<>();

    private record SavedItemLocation(ResourceLocation dimension, BlockPos pos) {}

    private ServerLifecycle() {}

    /**
     * Clears queued galleries, rotation-sound pacing, synchronized gesture state, and set-aside
     * reports for a new server session. The loader must separately initialize its world policy
     * before players log in.
     */
    public static void starting() {
        RenderGalleryGenerator.clear();
        StackInteractions.clearRotationSoundPacing();
        ServerGestureState.clearAll();
        reportedSavedItems.clear();
    }

    /**
     * Performs the same session reset as {@link #starting()}, then releases world policy, its
     * saver, and derived admission sets after server shutdown. Loader-owned cleanup remains the
     * loader's responsibility.
     */
    public static void stopped() {
        starting();
        ServerConfig.clear();
    }

    /**
     * Logs saved item stacks a block kept aside because they could not be read, naming the item ids
     * the kept entries carry. A location is reported the first time in a session, and again
     * whenever a load sets new entries aside.
     *
     * @param level the level the block is in
     * @param pos the block's position
     * @param result the outcome of loading the block's saved inventory
     * @param setAsideIds the item ids of every entry the block now keeps aside
     */
    public static void reportSavedItems(
            ServerLevel level,
            BlockPos pos,
            StackItemStorage.LoadResult result,
            Set<String> setAsideIds) {
        if (result.newlySetAside() == 0 && result.failedRetries() == 0) {
            return;
        }
        SavedItemLocation location =
                new SavedItemLocation(level.dimension().location(), pos.immutable());
        boolean firstReport = reportedSavedItems.add(location);
        if (result.newlySetAside() > 0 || firstReport) {
            SomeStacksCommon.LOGGER.warn(
                    "Kept saved item stack(s) aside in {} at {}: {} newly retained, {} failed"
                            + " retries; item ids: {}",
                    location.dimension(),
                    pos.toShortString(),
                    result.newlySetAside(),
                    result.failedRetries(),
                    String.join(", ", setAsideIds));
        }
    }

    /**
     * Sends the current policy snapshot to this player. World policy must already be initialized.
     *
     * @param player the player who logged in
     */
    public static void login(ServerPlayer player) {
        PlatformServices.sendConfig(player, ConfigSyncPkt.snapshot(ServerConfig.settings()));
    }

    /**
     * Removes this player's rotation-sound pacing and synchronized mode/modifier state.
     *
     * @param playerId the UUID of the player who logged out
     */
    public static void logout(UUID playerId) {
        StackInteractions.clearRotationSoundPacing(playerId);
        ServerGestureState.clear(playerId);
    }

    /**
     * Rereads and publishes the world's policy, the one sequence behind {@code /ss reload} and a
     * loader's own config-file reload. On success it resends command trees when gallery access
     * changed, and logs the active policy when it changed or {@code logUnchanged} asks for it. A
     * failed reload keeps the current policy and logs why.
     *
     * @param server the running server
     * @param logUnchanged whether to log the active policy even when the reload did not change it
     * @return whether the stored policy was published
     */
    public static boolean reloadPolicy(MinecraftServer server, boolean logUnchanged) {
        ServerConfig.Settings previous = ServerConfig.settings();
        if (!ServerConfig.reload()) return false;
        ServerConfig.Settings current = ServerConfig.settings();
        if (previous.galleryEnabled() != current.galleryEnabled()
                || previous.galleryPermissionLevel() != current.galleryPermissionLevel()) {
            for (ServerPlayer player : server.getPlayerList().getPlayers())
                server.getCommands().sendCommands(player);
        }
        if (logUnchanged || !previous.equals(current)) {
            ServerConfig.logActivePolicy();
        }
        return true;
    }

    /**
     * Broadcasts one encoded snapshot of the current policy to every player; policy files are not
     * reread.
     *
     * @param server the running server
     * @return the number of players the snapshot was sent to
     */
    public static int syncAllPlayers(MinecraftServer server) {
        PlatformServices.broadcastConfig(server, ConfigSyncPkt.snapshot(ServerConfig.settings()));
        return server.getPlayerList().getPlayerCount();
    }
}
