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
     * @param localPlayer the client's player to show a changed mode to, or null when there is none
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
     * @param type the stack type to ask about
     * @return true if the last published policy enables {@code type}
     */
    public static boolean isBlockTypeEnabled(BlockType type) {
        ConfigSyncPkt snapshot = policy.snapshot();
        return type.enabledAmong(
                snapshot.enableStorage(), snapshot.enableSingles(), snapshot.enableBar());
    }

    /**
     * The mod ids the server's render gallery 'list' form builds.
     *
     * @return the published gallery list; empty when it names none
     */
    public static List<String> genMods() {
        return policy.snapshot().genMods();
    }

    /**
     * Whether the server bars an item namespace from stacks.
     *
     * @param namespace the item namespace to check; matched exactly
     * @return true if {@code namespace} is in the published disabled-mod set
     */
    public static boolean isDisabled(String namespace) {
        return policy.denied().contains(namespace);
    }

    /**
     * Restores the default policy (every stack type enabled, both lists empty) and resets the
     * client update diagnostic, for when the connection ends.
     */
    public static void clear() {
        policy = defaults();
        StackBlockEntity.resetClientUpdateDiagnostic();
    }
}
