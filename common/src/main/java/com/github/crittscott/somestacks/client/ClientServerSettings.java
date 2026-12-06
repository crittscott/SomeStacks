package com.github.crittscott.somestacks.client;

import com.github.crittscott.somestacks.block.StackBlockEntity;
import com.github.crittscott.somestacks.network.ConfigSyncPkt;
import com.github.crittscott.somestacks.util.BlockType;

import net.minecraft.world.entity.player.Player;

import java.util.List;

import javax.annotation.Nullable;

/** Complete server policy snapshot, published and read on the client thread. */
public final class ClientServerSettings {
    /** The policy a client has before any server sends one: every type enabled, no lists. */
    private static final ConfigSyncPkt DEFAULTS =
            new ConfigSyncPkt(true, true, true, List.of(), List.of());

    private static ConfigSyncPkt snapshot = DEFAULTS;

    private ClientServerSettings() {}

    /**
     * The last policy the server sent, or everything enabled with empty lists before the first
     * arrives.
     *
     * @return the current policy snapshot, never null
     */
    public static ConfigSyncPkt snapshot() {
        return snapshot;
    }

    /**
     * Installs a received policy snapshot. A selected placement type the new policy disables is
     * advanced at once, with the mode message when a local player exists to show it; the login-time
     * sync can arrive before one does.
     *
     * @param packet the validated policy the server sent
     * @param localPlayer the local player to show a mode change to, or null when none exists yet
     */
    public static void apply(ConfigSyncPkt packet, @Nullable Player localPlayer) {
        snapshot = packet;
        if (ClientGestures.leaveDisabledMode() && localPlayer != null) {
            ClientGestures.displayModeMessage(localPlayer);
        }
    }

    /**
     * Whether the server's policy lets players place this stack type.
     *
     * @param type the stack block type to check
     * @return true when the server enables that type
     */
    public static boolean isBlockTypeEnabled(BlockType type) {
        return switch (type) {
            case STORAGE_STACK -> snapshot.enableStorage();
            case SINGLES_STACK -> snapshot.enableSingles();
            case BAR_STACK -> snapshot.enableBar();
        };
    }

    /**
     * The mod ids the server's gallery {@code list} form builds, in the server's configured order.
     *
     * @return the server's {@code gen_mods} list, empty before the first sync or when unset
     */
    public static List<String> genMods() {
        return snapshot.genMods();
    }

    /**
     * Whether the server's policy disables items from this namespace.
     *
     * @param namespace the item namespace (mod id) to check
     * @return true when the server's {@code disable_mods} list names it
     */
    public static boolean isDisabled(String namespace) {
        return snapshot.disabledMods().contains(namespace);
    }

    /**
     * Restores the policy a client has before any server sends one and resets the per-connection
     * client-update diagnostic. Called when the client leaves a server.
     */
    public static void clear() {
        snapshot = DEFAULTS;
        StackBlockEntity.resetClientUpdateDiagnostic();
    }
}
