package com.github.crittscott.somestacks.client;

import com.github.crittscott.somestacks.SomeStacksCommon;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.FastColor;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;

import javax.annotation.Nullable;

/**
 * What each item's bar looks like, loaded from {@code assets/<namespace>/textures/bars/**.json} and
 * reloaded with the resource packs. A mapping names a texture and an optional tint; an item no
 * mapping covers falls back to the base ingot texture with a tint derived from the item's own
 * sprite.
 *
 * <p>This is client resource data and is never synchronized, so two players may see the same bar
 * differently if their resource packs differ.
 */
public class BarTextureStore
        extends SimplePreparableReloadListener<
                Map<ResourceLocation, BarTextureStore.BarTextureData>> {
    /** The id that identifies this reload listener to loaders that require one. */
    public static final ResourceLocation RELOAD_LISTENER_ID =
            ResourceLocation.fromNamespaceAndPath(SomeStacksCommon.MODID, "bar_textures");

    /** Mapping files: {@code assets/<namespace>/textures/bars/**.json}. */
    private static final FileToIdConverter FILES = FileToIdConverter.json("textures/bars");

    private static final Gson GSON = new Gson();
    private static final Map<ResourceLocation, BarTextureData> textureMap = new HashMap<>();

    /**
     * Auto-tints for items no mapping covers, computed on first render and held until the next
     * reload.
     */
    private static final Map<ResourceLocation, BarTextureData> unmappedTints = new HashMap<>();

    private static final ResourceLocation DEFAULT_TEXTURE =
            ResourceLocation.fromNamespaceAndPath(
                    SomeStacksCommon.MODID, "block/minecraft/base_ingot");
    private static final BarTextureData FALLBACK =
            BarTextureData.tinted(DEFAULT_TEXTURE, BarTextureData.WHITE);
    private static final float BRIGHTEN_FACTOR = 0.1f;
    private static final int OPAQUE_PIXEL_ALPHA_THRESHOLD = 127;
    private static final String COMMENT_PREFIX = "_comment";
    private static final String FIELD_TEXTURE = "texture";
    private static final String FIELD_TINT = "tint";

    /**
     * Creates the bar-texture reload listener; each loader's client setup instantiates it and
     * registers it for client resource reloads.
     */
    public BarTextureStore() {}

    /**
     * A bar's texture and tint. {@code autoTint} is separate from {@code color} because white is a
     * valid authored color meaning "no tint," not a sentinel requesting automatic tinting.
     *
     * @param texture the bar texture's location
     * @param color the ARGB tint multiplied into the texture; white leaves it unchanged
     * @param autoTint whether the tint is still to be derived from the item's own sprite, in which
     *     case {@code color} is not used
     */
    public record BarTextureData(ResourceLocation texture, int color, boolean autoTint) {
        /** Opaque white in ARGB, the tint that leaves a texture unchanged. */
        public static final int WHITE = 0xFFFFFFFF;

        /**
         * Creates a mapping whose tint will be derived from the sprite and tint the item draws
         * with.
         *
         * @param texture the bar texture's location
         * @return an auto-tinted mapping for that texture
         */
        public static BarTextureData auto(ResourceLocation texture) {
            return new BarTextureData(texture, WHITE, true);
        }

        /**
         * Creates a mapping with its final authored or computed tint.
         *
         * @param texture the bar texture's location
         * @param color the ARGB tint
         * @return a mapping with that texture and tint
         */
        public static BarTextureData tinted(ResourceLocation texture, int color) {
            return new BarTextureData(texture, color, false);
        }

        /**
         * Returns the tint's red channel.
         *
         * @return the red channel of {@code color}, 0 to 255
         */
        public int red() {
            return FastColor.ARGB32.red(color);
        }

        /**
         * Returns the tint's green channel.
         *
         * @return the green channel of {@code color}, 0 to 255
         */
        public int green() {
            return FastColor.ARGB32.green(color);
        }

        /**
         * Returns the tint's blue channel.
         *
         * @return the blue channel of {@code color}, 0 to 255
         */
        public int blue() {
            return FastColor.ARGB32.blue(color);
        }

        /**
         * Returns the tint's alpha channel.
         *
         * @return the alpha channel of {@code color}, 0 to 255
         */
        public int alpha() {
            return FastColor.ARGB32.alpha(color);
        }
    }

    @Override
    protected Map<ResourceLocation, BarTextureData> prepare(
            ResourceManager resourceManager, ProfilerFiller profiler) {
        Map<ResourceLocation, BarTextureData> configMap = new HashMap<>();

        // Read in file order so that two files mapping one item resolve the same way every reload.
        for (Map.Entry<ResourceLocation, Resource> fileEntry :
                new TreeMap<>(FILES.listMatchingResources(resourceManager)).entrySet()) {
            ResourceLocation fileLocation = fileEntry.getKey();
            JsonObject root;
            try (BufferedReader reader =
                    new BufferedReader(
                            new InputStreamReader(
                                    fileEntry.getValue().open(), StandardCharsets.UTF_8))) {
                root = GSON.fromJson(reader, JsonObject.class);
            } catch (IOException | JsonParseException e) {
                SomeStacksCommon.LOGGER.warn(
                        "Failed to process file {}: {}", fileLocation, e.getMessage());
                continue;
            }
            if (root == null) {
                continue;
            }

            for (Map.Entry<String, JsonElement> entry : root.entrySet()) {
                String key = entry.getKey();
                if (key.startsWith(COMMENT_PREFIX)) continue;

                ResourceLocation itemLoc = ResourceLocation.tryParse(key);
                BarTextureData data = itemLoc == null ? null : parseEntry(entry.getValue());
                if (data == null) {
                    SomeStacksCommon.LOGGER.warn(
                            "Skipping bar mapping '{}' in {}: expected an item id mapped to a"
                                    + " texture id, or to an object with an optional texture id"
                                    + " and an RRGGBB or AARRGGBB tint",
                            key,
                            fileLocation);
                    continue;
                }
                configMap.put(itemLoc, data);
            }
        }

        return configMap;
    }

    /**
     * One mapping: a bare texture id, or an object with optional {@code texture} and {@code tint}.
     * An explicit tint is final, including white to disable tinting. Omitting the tint requests
     * automatic tinting from the item.
     *
     * @return the mapping, or null when the value or one of its fields is malformed.
     */
    @Nullable
    private static BarTextureData parseEntry(JsonElement value) {
        if (isString(value)) {
            ResourceLocation texture = ResourceLocation.tryParse(value.getAsString());
            return texture == null ? null : BarTextureData.auto(texture);
        }
        if (!value.isJsonObject()) {
            return null;
        }

        JsonObject obj = value.getAsJsonObject();
        ResourceLocation texture = DEFAULT_TEXTURE;
        if (obj.has(FIELD_TEXTURE)) {
            JsonElement named = obj.get(FIELD_TEXTURE);
            texture = isString(named) ? ResourceLocation.tryParse(named.getAsString()) : null;
            if (texture == null) {
                return null;
            }
        }
        if (!obj.has(FIELD_TINT)) {
            return BarTextureData.auto(texture);
        }
        JsonElement tint = obj.get(FIELD_TINT);
        Integer color = isString(tint) ? parseColor(tint.getAsString()) : null;
        return color == null ? null : BarTextureData.tinted(texture, color);
    }

    private static boolean isString(JsonElement element) {
        return element.isJsonPrimitive() && element.getAsJsonPrimitive().isString();
    }

    @Override
    protected void apply(
            Map<ResourceLocation, BarTextureData> prepared,
            ResourceManager resourceManager,
            ProfilerFiller profiler) {
        textureMap.clear();
        textureMap.putAll(prepared);
        unmappedTints.clear();
        SomeStacksCommon.LOGGER.info("Applied {} bar texture mappings", textureMap.size());
    }

    private static int calculateTintFromItemTexture(
            ResourceLocation itemLoc, ResourceManager resourceManager) {
        try {
            if (!BuiltInRegistries.ITEM.containsKey(itemLoc)) {
                return BarTextureData.WHITE;
            }
            Item item = BuiltInRegistries.ITEM.get(itemLoc);

            // Rendering multiplies a quad's sprite by its layer's tint, so the derived bar tint
            // must include both. The first quad drawn stands for the item.
            ItemCapture capture =
                    ItemCapture.capture(
                            new ItemStack(item), ItemDisplayContext.GUI, null, new PoseStack());
            if (capture.quads().isEmpty()) {
                return BarTextureData.WHITE;
            }
            ItemCapture.TintedQuad first = capture.quads().getFirst();
            return FastColor.ARGB32.multiply(
                    averageSpriteColor(first.quad().getSprite(), resourceManager),
                    FastColor.ARGB32.color(
                            0xFF,
                            FastColor.ARGB32.red(first.color()),
                            FastColor.ARGB32.green(first.color()),
                            FastColor.ARGB32.blue(first.color())));
        } catch (Exception e) {
            SomeStacksCommon.LOGGER.warn(
                    "Could not auto-calculate tint for {}: {}", itemLoc, e.getMessage(), e);
            return BarTextureData.WHITE;
        }
    }

    /**
     * The average color of {@code sprite}'s source texture, or white when there is none to read.
     */
    private static int averageSpriteColor(
            TextureAtlasSprite sprite, ResourceManager resourceManager) {
        ResourceLocation spriteName = sprite.contents().name();
        if (spriteName.equals(MissingTextureAtlasSprite.getLocation())) {
            return BarTextureData.WHITE;
        }

        ResourceLocation texturePath = getTextureResourceLocation(spriteName);

        NativeImage image = loadTextureImage(texturePath, resourceManager);
        if (image == null) {
            return BarTextureData.WHITE;
        }

        try {
            return analyzePixelsForTint(image);
        } finally {
            image.close();
        }
    }

    private static ResourceLocation getTextureResourceLocation(ResourceLocation spriteName) {
        String namespace = spriteName.getNamespace();
        String path = spriteName.getPath();
        return ResourceLocation.fromNamespaceAndPath(namespace, "textures/" + path + ".png");
    }

    @Nullable
    private static NativeImage loadTextureImage(
            ResourceLocation texturePath, ResourceManager resourceManager) {
        try {
            var resource = resourceManager.getResource(texturePath);
            if (resource.isEmpty()) {
                return null;
            }

            try (var inputStream = resource.get().open()) {
                return NativeImage.read(inputStream);
            }
        } catch (Exception e) {
            return null;
        }
    }

    private static int analyzePixelsForTint(NativeImage image) {
        long sumR = 0, sumG = 0, sumB = 0;
        int count = 0;

        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                int abgr = image.getPixelRGBA(x, y);
                int argb =
                        FastColor.ARGB32.color(
                                abgr >>> 24, abgr & 255, (abgr >>> 8) & 255, (abgr >>> 16) & 255);
                int a = FastColor.ARGB32.alpha(argb);

                if (a > OPAQUE_PIXEL_ALPHA_THRESHOLD) {
                    int r = FastColor.ARGB32.red(argb);
                    int g = FastColor.ARGB32.green(argb);
                    int b = FastColor.ARGB32.blue(argb);

                    sumR += r;
                    sumG += g;
                    sumB += b;
                    count++;
                }
            }
        }

        if (count == 0) {
            return BarTextureData.WHITE;
        }

        int avgR = (int) (sumR / count);
        int avgG = (int) (sumG / count);
        int avgB = (int) (sumB / count);

        // Brighten to compensate for dark outlines in ingot textures.
        int brightR = (int) Math.min(255, avgR + (255 - avgR) * BRIGHTEN_FACTOR);
        int brightG = (int) Math.min(255, avgG + (255 - avgG) * BRIGHTEN_FACTOR);
        int brightB = (int) Math.min(255, avgB + (255 - avgB) * BRIGHTEN_FACTOR);

        return FastColor.ARGB32.color(0xFF, brightR, brightG, brightB);
    }

    /** An {@code RRGGBB} or {@code AARRGGBB} color, optionally after {@code #}; null otherwise. */
    @Nullable
    private static Integer parseColor(String colorStr) {
        if (colorStr.startsWith("#")) {
            colorStr = colorStr.substring(1);
        }

        try {
            if (colorStr.length() == 6) {
                // RGB input: add full alpha.
                return (int) Long.parseLong("FF" + colorStr, 16);
            } else if (colorStr.length() == 8) {
                // ARGB input.
                return (int) Long.parseLong(colorStr, 16);
            }
        } catch (NumberFormatException e) {
            return null;
        }
        return null;
    }

    /**
     * Resolves an explicit bar mapping or the default texture. Automatic tints are derived and
     * cached on first render, when reloaded item models and atlas sprites are ready. Empty stacks
     * use the fallback mapping.
     *
     * @param stack the stored item whose bar is drawn
     * @return the item's mapping with its final tint, never auto-tinted and never null
     */
    public static BarTextureData getTexture(ItemStack stack) {
        if (stack.isEmpty()) return FALLBACK;

        ResourceLocation itemLoc = BuiltInRegistries.ITEM.getKey(stack.getItem());

        BarTextureData mapped = textureMap.get(itemLoc);
        if (mapped != null) {
            if (mapped.autoTint()) {
                mapped =
                        BarTextureData.tinted(
                                mapped.texture(),
                                calculateTintFromItemTexture(
                                        itemLoc, Minecraft.getInstance().getResourceManager()));
                textureMap.put(itemLoc, mapped);
            }
            return mapped;
        }

        return unmappedTints.computeIfAbsent(
                itemLoc,
                loc ->
                        BarTextureData.tinted(
                                DEFAULT_TEXTURE,
                                calculateTintFromItemTexture(
                                        loc, Minecraft.getInstance().getResourceManager())));
    }
}
