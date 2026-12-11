package com.github.crittscott.somestacks.client;

import com.github.crittscott.somestacks.block.StackBlockEntity;
import com.github.crittscott.somestacks.network.ConfigSyncPkt;
import com.github.crittscott.somestacks.util.BlockType;

import net.minecraft.world.entity.player.Player;

import java.util.List;
import java.util.Set;

import javax.annotation.Nullable;

/** Connection-owned server policy, published as one immutable value on the client thread. */
public final class ClientServerSettings {
    private record Policy(ConfigSyncPkt snapshot, Set<String> denied) {}

    private static Policy policy = defaults();

    private ClientServerSettings() {}

    private static Policy defaults() {
        return new Policy(new ConfigSyncPkt(true, true, true, List.of(), List.of()), Set.of());
    }

    /**
     * Publishes a snapshot the server sent, then moves the selected placement mode off a block type
     * it disables and, when a local player exists, shows the new mode.
     *
     * @param snapshot the complete policy the server sent
     * @param localPlayer the player to show a changed mode to, or null when none exists yet
     */
    public static void apply(ConfigSyncPkt snapshot, @Nullable Player localPlayer) {
        policy = new Policy(snapshot, Set.copyOf(snapshot.disabledMods()));
        if (ClientGestures.leaveDisabledMode() && localPlayer != null) {
            ClientGestures.displayModeMessage(localPlayer);
        }
    }

    /**
     * Whether the server enables a stack type. It decides only which modes the placement-mode
     * gesture may select; the server enforces the setting itself, so a stale copy here cannot
     * create a block the server has disabled.
     *
     * @param type the stack type to check
     * @return whether the current policy enables {@code type}
     */
    public static boolean isBlockTypeEnabled(BlockType type) {
        ConfigSyncPkt snapshot = policy.snapshot();
        return type.enabledAmong(
                snapshot.enableStorage(), snapshot.enableSingles(), snapshot.enableBar());
    }

    /**
     * The mod ids the server's gallery {@code list} form builds, in configured order.
     *
     * @return the namespaces, empty when the server sent none or the client is disconnected
     */
    public static List<String> genMods() {
        return policy.snapshot().genMods();
    }

    /**
     * Whether the server keeps a mod's items out of stacks.
     *
     * @param namespace the item namespace to check
     * @return true when {@code namespace} is on the server's disabled list
     */
    public static boolean isDisabled(String namespace) {
        return policy.denied().contains(namespace);
    }

    /**
     * Returns to the default policy, every stack type enabled and both lists empty, and restarts
     * the client block-update diagnostic for the next connection.
     */
    public static void clear() {
        policy = defaults();
        StackBlockEntity.resetClientUpdateDiagnostic();
    }
}
