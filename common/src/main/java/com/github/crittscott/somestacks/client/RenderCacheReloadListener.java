package com.github.crittscott.somestacks.client;

import com.github.crittscott.somestacks.client.measure.AutoRenderProfiles;

import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

/**
 * Clears model-dependent client caches after resource reload, and loads the two client settings
 * files the renderers read: the measured render cache and the user's render overrides. Both are
 * read and parsed on the reload's background thread and installed when it applies, so the first
 * stack drawn after startup does not stop to read them.
 */
public class RenderCacheReloadListener
        extends SimplePreparableReloadListener<RenderCacheReloadListener.Prepared> {
    /**
     * The two files as read during preparation.
     *
     * @param measuredCache the measured render cache file
     * @param userOverrides the user's render override file
     */
    record Prepared(
            AutoRenderProfiles.CacheFileRead measuredCache,
            ItemRenderOverrides.UserFileRead userOverrides) {}

    @Override
    protected Prepared prepare(ResourceManager resourceManager, ProfilerFiller profiler) {
        return new Prepared(AutoRenderProfiles.readCacheFile(), ItemRenderOverrides.readUserFile());
    }

    @Override
    protected void apply(
            Prepared prepared, ResourceManager resourceManager, ProfilerFiller profiler) {
        AutoRenderProfiles.onResourceReload(prepared.measuredCache());
        CubeRenderHelper.onResourceReload();
        ItemRenderOverrides.installUserFile(prepared.userOverrides());
    }
}
