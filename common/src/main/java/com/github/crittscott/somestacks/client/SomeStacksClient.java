package com.github.crittscott.somestacks.client;

import com.github.crittscott.somestacks.client.measure.AutoRenderProfiles;

/** Shared connection lifecycle; joining preserves policy received during native configuration. */
public final class SomeStacksClient {
    private SomeStacksClient() {}

    /**
     * Resets gesture sync on joining a server, so the next interaction sends the gesture state to
     * the new connection.
     */
    public static void onJoin() {
        ClientGestures.resetSync();
    }

    /**
     * Resets gesture sync, restores the default server policy, and saves the measured
     * render-profile cache on leaving a server.
     */
    public static void onDisconnect() {
        ClientGestures.resetSync();
        ClientServerSettings.clear();
        AutoRenderProfiles.saveCache();
    }

    /** Saves the measured render-profile cache as the client shuts down. */
    public static void onStopping() {
        AutoRenderProfiles.saveCache();
    }
}
