package com.github.crittscott.somestacks.client;

import java.util.List;
import java.util.Set;

/** Passive server lists used only when the local player invokes a render-authoring command. */
public final class ClientRenderToolState {
    private static List<String> genMods = List.of();
    private static Set<String> disabledMods = Set.of();

    private ClientRenderToolState() {}

    /**
     * Replaces both lists with immutable copies of a synced server snapshot.
     *
     * @param genMods the server's {@code gen_mods} namespaces, in server order
     * @param disabledMods the server's {@code disable_mods} namespaces
     */
    public static void replace(List<String> genMods, List<String> disabledMods) {
        ClientRenderToolState.genMods = List.copyOf(genMods);
        ClientRenderToolState.disabledMods = Set.copyOf(disabledMods);
    }

    /**
     * Returns the server's {@code gen_mods} namespaces, which the local list dump writes.
     *
     * @return the immutable namespace list, in server order; empty before any sync
     */
    public static List<String> genMods() {
        return genMods;
    }

    /**
     * Immutable synchronized namespace deny set used by local authoring commands.
     *
     * @return the server's {@code disable_mods} namespaces; empty before any sync
     */
    public static Set<String> disabledMods() {
        return disabledMods;
    }

    /**
     * Tells whether the server's {@code disable_mods} list names a namespace.
     *
     * @param namespace the mod namespace to check
     * @return whether local authoring commands must skip that namespace
     */
    public static boolean isDisabled(String namespace) {
        return disabledMods.contains(namespace);
    }
}
