package com.github.crittscott.somestacks.client;

import com.github.crittscott.somestacks.client.measure.AutoRenderProfiles;

/** Shared connection lifecycle; joining preserves policy received during native configuration. */
public final class SomeStacksClient {
    private SomeStacksClient() {}

    /** Joins a server: the next interaction sends the gesture state afresh. */
    public static void onJoin() {
        ClientGestures.resetSync();
    }

    /**
     * Leaves a server: forgets the sent gesture state and the server's policy, and saves the
     * measured render profile cache.
     */
    public static void onDisconnect() {
        ClientGestures.resetSync();
        ClientServerSettings.clear();
        AutoRenderProfiles.saveCache();
    }

    /** Stops the client, saving the measured render profile cache. */
    public static void onStopping() {
        AutoRenderProfiles.saveCache();
    }
}
