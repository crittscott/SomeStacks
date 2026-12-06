package com.github.crittscott.somestacks.client;

import com.github.crittscott.somestacks.client.measure.AutoRenderProfiles;

/**
 * Shared client connection lifecycle, called from each loader's native connection and shutdown
 * events.
 */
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

    /** Saves the measured render profile cache as the client shuts down. */
    public static void onStopping() {
        AutoRenderProfiles.saveCache();
    }
}
