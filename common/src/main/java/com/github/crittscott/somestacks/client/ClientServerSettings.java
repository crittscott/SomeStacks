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
        publish(snapshot);
        if (ClientGestures.leaveDisabledMode() && localPlayer != null) {
            ClientGestures.displayModeMessage(localPlayer);
        }
    }

    private static void publish(ConfigSyncPkt snapshot) {
        policy = new Policy(snapshot, Set.copyOf(snapshot.disabledMods()));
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
        return switch (type) {
            case STORAGE_STACK -> snapshot.enableStorage();
            case SINGLES_STACK -> snapshot.enableSingles();
            case BAR_STACK -> snapshot.enableBar();
        };
    }

    /**
     * Changes a flag through the same complete publication used by received snapshots.
     *
     * @param type the stack type whose flag changes
     * @param enabled the new value of that flag
     */
    public static void setBlockEnabled(BlockType type, boolean enabled) {
        ConfigSyncPkt previous = policy.snapshot();
        publish(
                new ConfigSyncPkt(
                        type == BlockType.STORAGE_STACK ? enabled : previous.enableStorage(),
                        type == BlockType.SINGLES_STACK ? enabled : previous.enableSingles(),
                        type == BlockType.BAR_STACK ? enabled : previous.enableBar(),
                        previous.genMods(),
                        previous.disabledMods()));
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
     * The item namespaces the server bars from stacks; client render commands refuse them.
     *
     * @return the published disabled-mod set; empty when none are disabled
     */
    public static Set<String> disabledMods() {
        return policy.denied();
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
     * Replaces authoring lists without changing the enabled stack types.
     *
     * @param genMods the new gallery list of mod ids
     * @param disabledMods the new list of item namespaces barred from stacks
     */
    public static void replace(List<String> genMods, List<String> disabledMods) {
        ConfigSyncPkt previous = policy.snapshot();
        publish(
                new ConfigSyncPkt(
                        previous.enableStorage(),
                        previous.enableSingles(),
                        previous.enableBar(),
                        genMods,
                        disabledMods));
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
