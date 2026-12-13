package com.github.crittscott.somestacks.client.measure;

import com.github.crittscott.somestacks.PlatformServices;
import com.github.crittscott.somestacks.SomeStacksCommon;
import com.github.crittscott.somestacks.client.CubeRenderHelper;
import com.github.crittscott.somestacks.client.ItemRenderOverrides;
import com.github.crittscott.somestacks.client.renderconfig.ItemRenderConfig;
import com.github.crittscott.somestacks.client.renderconfig.OverrideJsonCodec;
import com.github.crittscott.somestacks.client.renderconfig.RenderMode;
import com.github.crittscott.somestacks.client.renderconfig.RenderOffset;
import com.github.crittscott.somestacks.client.renderconfig.RenderProfile;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.BasePressurePlateBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.CarpetBlock;
import net.minecraft.world.phys.AABB;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;

import javax.annotation.Nullable;

/**
 * Per-item cache of measured render profiles, persisted client-side so each item is normally
 * measured only once across sessions.
 *
 * <p>Measurements describe baked models and are invalidated with them:
 *
 * <ul>
 *   <li>A measurement-format change rejects the previous algorithm's entries.
 *   <li>A mod-version change drops entries from that mod's namespace.
 *   <li>A resource reload that keeps the same packs, such as F3+T, drops the entire cache, file
 *       included, since a pack's files may have changed in place.
 *   <li>A different resource-pack selection rejects a cache stamped with another one.
 * </ul>
 *
 * Profiles are stamped with the pack selection they were measured under, recorded when the cache is
 * installed, rather than the selection at save time: they describe the models of those packs, and a
 * reload that changes packs saves the old profiles when the selection already holds the new list.
 * Profiles measured while a server's or world's resource pack is selected are never saved, because
 * every such pack has the same id, {@code server}, so a stamp cannot tell one server's pack from
 * another's. Joining such a server therefore saves the cache measured without it first, and leaving
 * reloads that cache.
 *
 * <p>The file is read and parsed on the resource reload's background thread ({@link
 * #readCacheFile}) and installed when the reload applies, so the first stack drawn does not wait
 * for it.
 */
public final class AutoRenderProfiles {
    private static final String KEY_FORMAT = "format";
    private static final String KEY_PACKS = "packs";
    private static final String KEY_VERSIONS = "versions";
    private static final String KEY_ENTRIES = "entries";

    static final int CACHE_FORMAT_VERSION = 2;
    private static final Gson GSON = new GsonBuilder().create();
    private static final Gson PRETTY_GSON = new GsonBuilder().setPrettyPrinting().create();

    /** Fraction of a stack cell the fitted model should span. */
    private static final float TARGET_FILL = 0.9f;

    /**
     * Thinnest-to-longest axis ratio below which geometry is treated as a flat card, catching
     * models that report gui3d but draw no real depth.
     */
    private static final float FLAT_RATIO = 0.1f;

    private static final float MIN_EXTENT = 0.001f;
    private static final float BUTTON_FIT_SCALE = 0.75f;

    private static final Map<Item, RenderProfile> CACHE = new HashMap<>();
    private static boolean cacheLoaded = false;
    private static boolean dirty = false;
    private static boolean initialResourceLoadSeen = false;

    /** The pack selection the in-memory profiles were measured under. */
    private static String recordedPacks = "";

    /** Whether {@link #recordedPacks} may be saved: it holds no server or world pack. */
    private static boolean recordedPersistable = false;

    private AutoRenderProfiles() {}

    /**
     * {@code measured_cache.json} as read from disk: absent (all null), unreadable (a failure), or
     * read, with its entries parsed when its format is current.
     *
     * @param root the file's top-level object, or null when absent, unreadable, or empty
     * @param entries the parsed entries when the format is current and has them, otherwise null
     * @param malformed how many encoded entries did not parse
     * @param failure the read or parse failure, or null
     */
    public record CacheFileRead(
            @Nullable JsonObject root,
            @Nullable Map<ResourceLocation, ItemRenderConfig> entries,
            int malformed,
            @Nullable Exception failure) {}

    /**
     * The measured render profile for {@code stack}'s item, computing and caching it on first
     * request. Later calls for the same item return the cached profile without re-measuring.
     *
     * @param stack the nonempty stack whose item is measured
     * @return the item's measured profile, never null
     */
    public static RenderProfile get(ItemStack stack) {
        loadCacheOnce();
        RenderProfile profile = CACHE.get(stack.getItem());
        if (profile == null) {
            profile = compute(stack);
            CACHE.put(stack.getItem(), profile);
            dirty = true;
        }
        return profile;
    }

    /**
     * Brings the cache up to date with a resource reload, given the file as the reload read it. The
     * first reload is the initial resource load and installs the file. A later one that keeps the
     * same packs discards memory and, when those packs may be saved, the file: models may have
     * changed under them. A later one that changes the packs first saves unsaved profiles under the
     * packs they were measured under, then installs the file, whose pack check decides; when that
     * save just rewrote the file, it is stamped with the old packs, so the read taken before it is
     * not installed and the cache starts empty.
     *
     * @param read the measured cache file, read during the reload's preparation
     */
    public static void onResourceReload(CacheFileRead read) {
        ModelMeasurement.onResourceReload();
        ItemRenderOverrides.clearResolvedProfiles();
        String packs = selectedPackIds();
        if (!initialResourceLoadSeen) {
            initialResourceLoadSeen = true;
            if (!cacheLoaded) {
                install(read, packs);
            }
            return;
        }

        int clearedProfiles = CACHE.size();
        if (packs.equals(recordedPacks)) {
            boolean deleted = recordedPersistable && deleteCacheFile();
            CACHE.clear();
            startEmpty(packs, false);
            if (clearedProfiles > 0 || deleted) {
                SomeStacksCommon.LOGGER.info(
                        "Cleared measured render cache after resource reload ({} in-memory profile(s))",
                        clearedProfiles);
            }
            return;
        }

        boolean wrote = saveCache();
        CACHE.clear();
        if (wrote) {
            startEmpty(packs, true);
            SomeStacksCommon.LOGGER.info(
                    "Saved {} measured render profile(s) for the previous resource packs; measuring"
                            + " again for the selected ones",
                    clearedProfiles);
            return;
        }
        install(read, packs);
    }

    /**
     * Writes the measured profiles to {@code measured_cache.json}, stamped with the packs they were
     * measured under and each namespace's mod version, when they changed since the last write and
     * those packs hold no server or world pack; a write failure is logged and leaves the cache
     * dirty for the next call.
     *
     * @return whether the file was written
     */
    public static boolean saveCache() {
        if (!dirty || !recordedPersistable) {
            return false;
        }

        Map<ResourceLocation, ItemRenderConfig> entries = new TreeMap<>();
        JsonObject versions = new JsonObject();
        for (Map.Entry<Item, RenderProfile> entry : CACHE.entrySet()) {
            ResourceLocation id = BuiltInRegistries.ITEM.getKey(entry.getKey());
            RenderProfile profile = entry.getValue();
            entries.put(
                    id, new ItemRenderConfig(profile.mode(), profile.scale(), profile.offset()));
            if (!versions.has(id.getNamespace())) {
                versions.addProperty(
                        id.getNamespace(), PlatformServices.modVersion(id.getNamespace()));
            }
        }

        JsonObject root = new JsonObject();
        root.addProperty(KEY_FORMAT, CACHE_FORMAT_VERSION);
        root.addProperty(KEY_PACKS, recordedPacks);
        root.add(KEY_VERSIONS, versions);
        root.add(KEY_ENTRIES, OverrideJsonCodec.toJson(entries));

        Path cacheFile = cacheFile();
        try {
            Files.createDirectories(cacheFile.getParent());
            Files.writeString(cacheFile, PRETTY_GSON.toJson(root));
            dirty = false;
            return true;
        } catch (IOException e) {
            SomeStacksCommon.LOGGER.warn("Failed to write {}", cacheFile, e);
            return false;
        }
    }

    /**
     * Reads and parses {@code measured_cache.json} without touching the cache, so a resource reload
     * can do it on its background thread. Never throws: a failure is returned, since a throw would
     * fail the whole reload.
     *
     * @return the file as read
     */
    public static CacheFileRead readCacheFile() {
        Path cacheFile = cacheFile();
        if (!Files.exists(cacheFile)) {
            return new CacheFileRead(null, null, 0, null);
        }
        try {
            JsonObject root = GSON.fromJson(Files.readString(cacheFile), JsonObject.class);
            if (!isCurrentCacheFormat(root) || !root.has(KEY_ENTRIES)) {
                return new CacheFileRead(root, null, 0, null);
            }
            JsonObject encodedEntries = root.getAsJsonObject(KEY_ENTRIES);
            Map<ResourceLocation, ItemRenderConfig> entries =
                    OverrideJsonCodec.parse(encodedEntries, cacheFile.toString()).entries();
            return new CacheFileRead(root, entries, encodedEntries.size() - entries.size(), null);
        } catch (IOException | RuntimeException e) {
            // RuntimeException: Gson reports malformed JSON and a wrongly typed member this way.
            return new CacheFileRead(null, null, 0, e);
        }
    }

    /** Reads and installs the file on first use, when no resource reload has installed it. */
    private static void loadCacheOnce() {
        if (!cacheLoaded) {
            install(readCacheFile(), selectedPackIds());
        }
    }

    /**
     * Installs a read of the cache file as the profiles measured under {@code packs}, keeping only
     * entries in the current format, written under the same packs, for the installed version of
     * their mod, and naming a registered item.
     */
    private static void install(CacheFileRead read, String packs) {
        startEmpty(packs, false);
        Path cacheFile = cacheFile();
        Exception failure = read.failure();
        if (failure != null) {
            SomeStacksCommon.LOGGER.warn("Failed to read {}", cacheFile, failure);
            return;
        }
        JsonObject root = read.root();
        if (root == null) {
            return;
        }
        Map<ResourceLocation, ItemRenderConfig> entries = read.entries();
        if (entries == null) {
            dirty = true;
            SomeStacksCommon.LOGGER.info(
                    "Discarded measured render cache {} because its format is obsolete or invalid",
                    cacheFile);
            return;
        }
        try {
            // Measurements read baked models, which a resource pack rewrites as surely as a mod
            // update does. A cache written under a different set of packs describes models that are
            // no longer loaded, so none of it is kept.
            String filePacks = root.has(KEY_PACKS) ? root.get(KEY_PACKS).getAsString() : null;
            if (filePacks == null || !filePacks.equals(packs)) {
                dirty = true;
                SomeStacksCommon.LOGGER.info(
                        "Discarded measured render cache {} because the selected resource packs changed",
                        cacheFile);
                return;
            }

            JsonObject versions =
                    root.has(KEY_VERSIONS) ? root.getAsJsonObject(KEY_VERSIONS) : new JsonObject();
            Map<String, Boolean> currentVersion = new HashMap<>();
            int skipped = read.malformed();
            for (Map.Entry<ResourceLocation, ItemRenderConfig> entry : entries.entrySet()) {
                ResourceLocation id = entry.getKey();
                ItemRenderConfig config = entry.getValue();
                if (config.mode() == null || config.scale() == null || config.offset() == null) {
                    dirty = true;
                    skipped++;
                    continue;
                }
                String namespace = id.getNamespace();
                boolean sameVersion =
                        currentVersion.computeIfAbsent(
                                namespace,
                                ns -> {
                                    JsonElement recorded = versions.get(ns);
                                    return recorded != null
                                            && recorded.getAsString()
                                                    .equals(PlatformServices.modVersion(ns));
                                });
                if (!sameVersion || !BuiltInRegistries.ITEM.containsKey(id)) {
                    dirty = true;
                    skipped++;
                    continue;
                }
                Item item = BuiltInRegistries.ITEM.get(id);
                CACHE.put(item, new RenderProfile(config.mode(), config.scale(), config.offset()));
            }
            SomeStacksCommon.LOGGER.info(
                    "Loaded {} measured render profile(s) from {}; skipped {} stale or invalid cache entries",
                    CACHE.size(),
                    cacheFile,
                    skipped);
        } catch (RuntimeException e) {
            // Gson reports a wrongly typed member (a packs or version that is not a string) this
            // way.
            CACHE.clear();
            SomeStacksCommon.LOGGER.warn("Failed to read {}", cacheFile, e);
        }
    }

    /**
     * Starts an empty cache measured under {@code packs}.
     *
     * @param packs the current pack selection
     * @param staleFile whether the file holds profiles for other packs and should be overwritten at
     *     the next save
     */
    private static void startEmpty(String packs, boolean staleFile) {
        cacheLoaded = true;
        dirty = staleFile;
        recordedPacks = packs;
        recordedPersistable = persistablePacks();
    }

    /** Deletes the cache file; returns whether it existed. */
    private static boolean deleteCacheFile() {
        Path cacheFile = cacheFile();
        try {
            return Files.deleteIfExists(cacheFile);
        } catch (IOException e) {
            SomeStacksCommon.LOGGER.warn("Failed to delete {}", cacheFile, e);
            return false;
        }
    }

    /**
     * Whether profiles measured under the current selection may be saved: no selected pack is a
     * server's or world's resource pack.
     */
    private static boolean persistablePacks() {
        for (Pack pack : Minecraft.getInstance().getResourcePackRepository().getSelectedPacks()) {
            PackSource source = pack.getPackSource();
            if (source.equals(PackSource.SERVER) || source.equals(PackSource.WORLD)) {
                return false;
            }
        }
        return true;
    }

    private static Path cacheFile() {
        return PlatformServices.modConfigFolder().resolve("measured_cache.json");
    }

    static boolean isCurrentCacheFormat(@Nullable JsonObject root) {
        if (root == null || !root.has(KEY_FORMAT)) {
            return false;
        }
        try {
            return root.get(KEY_FORMAT).getAsInt() == CACHE_FORMAT_VERSION;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** The enabled resource packs in application order, which determines the baked models. */
    private static String selectedPackIds() {
        return String.join(
                "\n", Minecraft.getInstance().getResourcePackRepository().getSelectedIds());
    }

    private static RenderProfile compute(ItemStack stack) {
        // Blocks whose art lies in the horizontal plane read as a one-pixel edge when
        // projected flat, so they are presented the way an inventory slot shows them.
        float scaleFactor = fitScaleFactor(stack);

        if (wantsGuiPresentation(stack)) {
            ModelMeasurement.Result guiResult = ModelMeasurement.measureGui(stack);
            RenderProfile fitted = fit(guiResult, RenderMode.GUI, scaleFactor);
            if (fitted != null) {
                return fitted;
            }
        }

        ModelMeasurement.Result result = ModelMeasurement.measure(stack);
        RenderMode mode = selectMode(result);
        if (mode == RenderMode.TWO_D) {
            return new RenderProfile(RenderMode.TWO_D, 1.0f, RenderOffset.ZERO);
        }

        RenderProfile fitted = fit(result, RenderMode.THREE_D, scaleFactor);
        return fitted != null
                ? fitted
                : new RenderProfile(RenderMode.THREE_D, 1.0f, RenderOffset.ZERO);
    }

    /** Chooses a mode only from measurement facts, separate from item lookup and caching. */
    static RenderMode selectMode(ModelMeasurement.Result result) {
        if (!result.flatProjectionAvailable()) {
            return RenderMode.THREE_D;
        }

        AABB bounds = result.bounds();
        if (bounds == null) {
            return RenderMode.THREE_D;
        }

        double xSize = bounds.getXsize();
        double ySize = bounds.getYsize();
        double zSize = bounds.getZsize();
        double minExtent = Math.min(xSize, Math.min(ySize, zSize));
        double maxExtent = Math.max(xSize, Math.max(ySize, zSize));
        if (maxExtent < MIN_EXTENT) {
            return RenderMode.THREE_D;
        }

        boolean flatByModel = !result.gui3d();
        boolean flatByShape = minExtent / maxExtent < FLAT_RATIO;
        return flatByModel || flatByShape ? RenderMode.TWO_D : RenderMode.THREE_D;
    }

    /**
     * Fits measured bounds to a stack cell. Returns null when the measurement produced nothing
     * usable, leaving the caller to fall back.
     */
    @Nullable
    private static RenderProfile fit(
            ModelMeasurement.Result result, RenderMode mode, float scaleFactor) {
        AABB bounds = result.bounds();
        if (bounds == null) {
            return null;
        }

        double maxExtent =
                Math.max(bounds.getXsize(), Math.max(bounds.getYsize(), bounds.getZsize()));
        if (maxExtent < MIN_EXTENT) {
            return null;
        }

        float scale =
                (float) (TARGET_FILL * scaleFactor * CubeRenderHelper.CELL_LOCAL_SIZE / maxExtent);
        scale = Math.max(OverrideJsonCodec.MIN_SCALE, Math.min(OverrideJsonCodec.MAX_SCALE, scale));

        // The measured bounds already include the renderer's -0.5 shift, so the geometry
        // center directly gives the offset that recenters it on the cell center.
        RenderOffset offset =
                new RenderOffset(
                        (float) (-scale * (bounds.minX + bounds.maxX) * 0.5),
                        (float) (-scale * (bounds.minY + bounds.maxY) * 0.5),
                        (float) (-scale * (bounds.minZ + bounds.maxZ) * 0.5));

        return new RenderProfile(mode, scale, offset);
    }

    /**
     * Scale applied after fitting a model to the cell. Small block families such as buttons require
     * a lower factor or automatic fitting exaggerates their size relative to nearby blocks.
     */
    private static float fitScaleFactor(ItemStack stack) {
        if (stack.getItem() instanceof BlockItem blockItem
                && blockItem.getBlock() instanceof ButtonBlock) {
            return BUTTON_FIT_SCALE;
        }
        return 1.0f;
    }

    private static boolean wantsGuiPresentation(ItemStack stack) {
        if (!(stack.getItem() instanceof BlockItem blockItem)) {
            return false;
        }
        Block block = blockItem.getBlock();
        return block instanceof BasePressurePlateBlock || block instanceof CarpetBlock;
    }
}
