package com.github.crittscott.somestacks.client;

import java.util.List;
import java.util.Set;

/** Passive server lists used only when the local player invokes a render-authoring command. */
public final class ClientRenderToolState {
    private static List<String> genMods = List.of();
    private static Set<String> disabledMods = Set.of();

    private ClientRenderToolState() {}

    /**
     * Publishes a complete server snapshot of both lists, replacing the previous ones.
     *
     * @param genMods the mod ids in the server's {@code gen_mods} gallery list, in server order
     * @param disabledMods the namespaces whose items the server bars from stacks
     */
    public static void replace(List<String> genMods, List<String> disabledMods) {
        ClientRenderToolState.genMods = List.copyOf(genMods);
        ClientRenderToolState.disabledMods = Set.copyOf(disabledMods);
    }

    /**
     * The server's {@code gen_mods} gallery list, which the client's list-form dump covers.
     *
     * @return the immutable list of mod ids, in server order; empty before any sync
     */
    public static List<String> genMods() {
        return genMods;
    }

    /**
     * Immutable synchronized namespace deny set used by local authoring commands.
     *
     * @return the disabled namespaces; empty before any sync
     */
    public static Set<String> disabledMods() {
        return disabledMods;
    }

    /**
     * Whether the server bars a namespace's items from stacks.
     *
     * @param namespace the mod namespace to check
     * @return true when the synchronized deny set contains it
     */
    public static boolean isDisabled(String namespace) {
        return disabledMods.contains(namespace);
    }
}
