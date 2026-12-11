package com.github.crittscott.somestacks.client;

import com.github.crittscott.somestacks.client.measure.AutoRenderProfiles;

/** Shared connection lifecycle; joining preserves policy received during native configuration. */
public final class SomeStacksClient {
    private SomeStacksClient() {}

    /** Resets gesture sync so the first interaction on the new connection sends its state. */
    public static void onJoin() {
        ClientGestures.resetSync();
    }

    /**
     * Resets gesture sync, returns server settings to their defaults, and saves the measured render
     * profile cache when it changed.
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

    /** Saves the measured render-profile cache before the client shuts down. */
    public static void onStopping() {
        AutoRenderProfiles.saveCache();
    }
}
