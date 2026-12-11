package com.github.crittscott.somestacks.client;

import com.github.crittscott.somestacks.client.measure.AutoRenderProfiles;

/** Shared connection lifecycle; joining preserves policy received during native configuration. */
public final class SomeStacksClient {
    private SomeStacksClient() {}

    /** On joining a server, forces the next interaction to send gesture state to the new server. */
    public static void onJoin() {
        ClientGestures.resetSync();
    }

    /**
     * On leaving a server, resets gesture sync, restores the default server policy, and saves the
     * measured render-profile cache.
     */
    public static void onDisconnect() {
        ClientGestures.resetSync();
        ClientServerSettings.clear();
        AutoRenderProfiles.saveCache();
    }

    /**
     * Drops every render cache built from baked models after a client resource reload: resource
     * pack profiles first, then the resolved profiles and prepared stack models that read them,
     * then Bar sprite UV regions.
     */
    public static void onResourceReload() {
        AutoRenderProfiles.onResourceReload();
        ItemRenderOverrides.clearResolvedProfiles();
        CubeRenderHelper.onResourceReload();
        BarStackBER.onResourceReload();
    }

    /** On client shutdown, saves the measured render-profile cache. */
    public static void onStopping() {
        AutoRenderProfiles.saveCache();
    }
}
