package com.github.crittscott.somestacks.client;

import com.github.crittscott.somestacks.client.measure.AutoRenderProfiles;

/** Shared connection lifecycle; joining preserves policy received during native configuration. */
public final class SomeStacksClient {
    private SomeStacksClient() {}

    /** Resets gesture sync so the first interaction on the new connection sends full state. */
    public static void onJoin() {
        ClientGestures.resetSync();
    }

    /**
     * Resets gesture sync, drops the server's policy, and saves the measured render-profile cache.
     */
    public static void onDisconnect() {
        ClientGestures.resetSync();
        ClientServerSettings.clear();
        AutoRenderProfiles.saveCache();
    }

    /** Saves the measured render-profile cache before the client shuts down. */
    public static void onStopping() {
        AutoRenderProfiles.saveCache();
    }
}
