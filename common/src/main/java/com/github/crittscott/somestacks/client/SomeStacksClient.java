package com.github.crittscott.somestacks.client;

import com.github.crittscott.somestacks.client.measure.AutoRenderProfiles;

/** Shared connection lifecycle; joining preserves policy received during native configuration. */
public final class SomeStacksClient {
    private SomeStacksClient() {}

    /** Makes the next interaction send gesture state to the newly joined server. */
    public static void onJoin() {
        ClientGestures.resetSync();
    }

    /**
     * Forgets the server connection's gesture state and policy, and saves the measured render
     * profile cache.
     */
    public static void onDisconnect() {
        ClientGestures.resetSync();
        ClientServerSettings.clear();
        AutoRenderProfiles.saveCache();
    }

    /**
     * Drops every render cache built from baked models after a client resource reload: resource
     * pack profiles first, then the prepared stack models that read them.
     */
    public static void onResourceReload() {
        AutoRenderProfiles.onResourceReload();
        CubeRenderHelper.onResourceReload();
    }

    /** Saves the measured render profile cache as the client shuts down. */
    public static void onStopping() {
        AutoRenderProfiles.saveCache();
    }
}
