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
 *   <li>A manual resource reload drops the entire cache.
 *   <li>A different resource-pack selection between sessions rejects the persisted cache.
 * </ul>
 *
 * The initial resource reload must preserve the persisted cache long enough to compare its recorded
 * mod versions and resource-pack list with the current client.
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

    private AutoRenderProfiles() {}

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
     * The first invocation is the initial resource load and keeps the persisted cache; any later
     * invocation is a genuine reload that may have changed models, so both the in-memory cache and
     * the file are discarded.
     */
    public static void onResourceReload() {
        ModelMeasurement.onResourceReload();
        ItemRenderOverrides.clearResolvedProfiles();
        if (!initialResourceLoadSeen) {
            initialResourceLoadSeen = true;
            return;
        }
        int clearedProfiles = CACHE.size();
        CACHE.clear();
        cacheLoaded = true;
        dirty = false;
        Path cacheFile = cacheFile();
        boolean deleted = false;
        try {
            deleted = Files.deleteIfExists(cacheFile);
        } catch (IOException e) {
            SomeStacksCommon.LOGGER.warn("Failed to delete {}: {}", cacheFile, e.getMessage());
        }
        if (clearedProfiles > 0 || deleted) {
            SomeStacksCommon.LOGGER.info(
                    "Cleared measured render cache after resource reload ({} in-memory profile(s))",
                    clearedProfiles);
        }
    }

    /**
     * Writes the measured profiles to {@code measured_cache.json}, stamped with the selected packs
     * and each namespace's mod version, when they changed since the last write; a write failure is
     * logged and leaves the cache dirty for the next call.
     */
    public static void saveCache() {
        if (!dirty) {
            return;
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
        root.addProperty(KEY_PACKS, selectedPackIds());
        root.add(KEY_VERSIONS, versions);
        root.add(KEY_ENTRIES, OverrideJsonCodec.toJson(entries));

        Path cacheFile = cacheFile();
        try {
            Files.createDirectories(cacheFile.getParent());
            Files.writeString(cacheFile, PRETTY_GSON.toJson(root));
            dirty = false;
        } catch (IOException e) {
            SomeStacksCommon.LOGGER.warn("Failed to write {}: {}", cacheFile, e.getMessage());
        }
    }

    private static void loadCacheOnce() {
        if (cacheLoaded) {
            return;
        }
        cacheLoaded = true;

        Path cacheFile = cacheFile();
        if (!Files.exists(cacheFile)) {
            return;
        }
        try {
            JsonObject root = GSON.fromJson(Files.readString(cacheFile), JsonObject.class);
            if (!isCurrentCacheFormat(root) || !root.has(KEY_ENTRIES)) {
                dirty = true;
                SomeStacksCommon.LOGGER.info(
                        "Discarded measured render cache {} because its format is obsolete or invalid",
                        cacheFile);
                return;
            }

            // Measurements read baked models, which a resource pack rewrites as surely as a mod
            // update does. A cache written under a different set of packs describes models that are
            // no longer loaded, so none of it is kept.
            String packs = root.has(KEY_PACKS) ? root.get(KEY_PACKS).getAsString() : null;
            if (packs == null || !packs.equals(selectedPackIds())) {
                dirty = true;
                SomeStacksCommon.LOGGER.info(
                        "Discarded measured render cache {} because the selected resource packs changed",
                        cacheFile);
                return;
            }

            JsonObject versions =
                    root.has(KEY_VERSIONS) ? root.getAsJsonObject(KEY_VERSIONS) : new JsonObject();

            JsonObject encodedEntries = root.getAsJsonObject(KEY_ENTRIES);
            Map<ResourceLocation, ItemRenderConfig> entries =
                    OverrideJsonCodec.parse(encodedEntries, cacheFile.toString()).entries();
            int skipped = encodedEntries.size() - entries.size();
            for (Map.Entry<ResourceLocation, ItemRenderConfig> entry : entries.entrySet()) {
                ResourceLocation id = entry.getKey();
                ItemRenderConfig config = entry.getValue();
                if (config.mode() == null || config.scale() == null || config.offset() == null) {
                    dirty = true;
                    skipped++;
                    continue;
                }
                JsonElement recorded = versions.get(id.getNamespace());
                if (recorded == null
                        || !recorded.getAsString()
                                .equals(PlatformServices.modVersion(id.getNamespace()))) {
                    dirty = true;
                    skipped++;
                    continue;
                }
                if (!BuiltInRegistries.ITEM.containsKey(id)) {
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
        } catch (Exception e) {
            SomeStacksCommon.LOGGER.warn("Failed to read {}: {}", cacheFile, e.getMessage());
        }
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
