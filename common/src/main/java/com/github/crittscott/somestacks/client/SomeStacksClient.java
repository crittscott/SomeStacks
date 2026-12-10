package com.github.crittscott.somestacks.client;

import com.github.crittscott.somestacks.SomeStacksCommon;
import com.github.crittscott.somestacks.client.measure.AutoRenderProfiles;

import net.minecraft.resources.ResourceLocation;

/** Shared connection lifecycle; joining preserves policy received during native configuration. */
public final class SomeStacksClient {
    /**
     * The id of the client reload listener that calls {@link #onResourceReload()} to drop render
     * caches tied to the replaced resources.
     */
    public static final ResourceLocation RENDER_CACHE_RELOAD_LISTENER_ID =
            ResourceLocation.fromNamespaceAndPath(SomeStacksCommon.MODID, "render_caches");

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
     * pack profiles first, then the resolved profiles and prepared stack models that read them,
     * then Bar sprite UV regions.
     */
    public static void onResourceReload() {
        AutoRenderProfiles.onResourceReload();
        ItemRenderOverrides.clearResolvedProfiles();
        CubeRenderHelper.onResourceReload();
        BarStackBER.onResourceReload();
    }

    /** Saves the measured render profile cache as the client shuts down. */
    public static void onStopping() {
        AutoRenderProfiles.saveCache();
    }
}
