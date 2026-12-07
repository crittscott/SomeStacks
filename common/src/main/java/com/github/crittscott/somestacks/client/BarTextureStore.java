package com.github.crittscott.somestacks.client;

import com.github.crittscott.somestacks.SomeStacksCommon;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.atlas.SpriteSource;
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
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Function;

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
    /** The id this store registers under as a client resource reload listener. */
    public static final ResourceLocation RELOAD_LISTENER_ID =
            ResourceLocation.fromNamespaceAndPath(SomeStacksCommon.MODID, "bar_textures");

    /** Mapping files: {@code assets/<namespace>/textures/bars/**.json}. */
    private static final FileToIdConverter FILES = FileToIdConverter.json("textures/bars");

    private static final Gson GSON = new Gson();

    /** Creates a reload listener; every instance loads into the same shared mapping tables. */
    public BarTextureStore() {}

    /**
     * Resource-pack mappings; an automatic-tint entry is replaced by its derived tint on first
     * render.
     */
    private static final Map<ResourceLocation, BarTextureData> textureMap = new HashMap<>();

    /**
     * Auto-tints for items no mapping covers, computed on first render and held until the next
     * reload.
     */
    private static final Map<ResourceLocation, BarTextureData> unmappedTints = new HashMap<>();

    private static final ResourceLocation DEFAULT_TEXTURE =
            ResourceLocation.fromNamespaceAndPath(
                    SomeStacksCommon.MODID, "block/minecraft/base_ingot");
    private static final float BRIGHTEN_FACTOR = 0.1f;
    private static final int OPAQUE_PIXEL_ALPHA_THRESHOLD = 127;
    private static final String COMMENT_PREFIX = "_comment";
    private static final String FIELD_TEXTURE = "texture";
    private static final String FIELD_TINT = "tint";

    private static final Codec<Integer> COLOR_CODEC =
            Codec.STRING.comapFlatMap(
                    value -> {
                        Integer color = parseColor(value);
                        return color == null
                                ? DataResult.error(() -> "Invalid color: " + value)
                                : DataResult.success(color);
                    },
                    color -> String.format("#%08X", color));
    private static final Codec<BarTextureData> OBJECT_CODEC =
            RecordCodecBuilder.create(instance ->
                    instance.group(
                                    ResourceLocation.CODEC
                                            .optionalFieldOf(FIELD_TEXTURE, DEFAULT_TEXTURE)
                                            .forGetter(BarTextureData::texture),
                                    COLOR_CODEC
                                            .optionalFieldOf(FIELD_TINT)
                                            .forGetter(data ->
                                                    data.autoTint()
                                                            ? Optional.empty()
                                                            : Optional.of(data.color())))
                            .apply(
                                    instance,
                                    (texture, tint) ->
                                            tint.map(color -> BarTextureData.tinted(texture, color))
                                                    .orElseGet(
                                                            () -> BarTextureData.auto(texture))));

    /**
     * One mapping: a bare texture id, or an object with optional {@code texture} and {@code tint}.
     * An explicit tint is final, including white to disable tinting. Omitting the tint requests
     * automatic tinting from the item.
     */
    private static final Codec<BarTextureData> ENTRY_CODEC =
            Codec.either(ResourceLocation.CODEC, OBJECT_CODEC)
                    .xmap(
                            entry -> entry.map(BarTextureData::auto, Function.identity()),
                            Either::right);

    /**
     * A bar's texture and tint. {@code autoTint} is separate from {@code color} because white is a
     * valid authored color meaning "no tint," not a sentinel requesting automatic tinting.
     *
     * @param texture the block-atlas sprite id the bar is drawn with
     * @param color the ARGB tint multiplied into the texture; {@link #WHITE} draws it untinted
     * @param autoTint whether the tint is still to be derived from the item, in which case {@code
     *     color} is a placeholder
     */
    public record BarTextureData(ResourceLocation texture, int color, boolean autoTint) {
        /** Opaque white ARGB, the tint that leaves the texture unchanged. */
        public static final int WHITE = 0xFFFFFFFF;

        /**
         * Creates a mapping whose tint will be derived from the sprite and tint the item draws
         * with.
         *
         * @param texture the block-atlas sprite id the bar is drawn with
         * @return an automatic-tint mapping for {@code texture}
         */
        public static BarTextureData auto(ResourceLocation texture) {
            return new BarTextureData(texture, WHITE, true);
        }

        /**
         * Creates a mapping with its final authored or computed tint.
         *
         * @param texture the block-atlas sprite id the bar is drawn with
         * @param color the ARGB tint
         * @return a mapping with {@code color} as its final tint
         */
        public static BarTextureData tinted(ResourceLocation texture, int color) {
            return new BarTextureData(texture, color, false);
        }

        /**
         * Returns the red channel of the tint.
         *
         * @return the tint's red component, 0 to 255
         */
        public int red() {
            return FastColor.ARGB32.red(color);
        }

        /**
         * Returns the green channel of the tint.
         *
         * @return the tint's green component, 0 to 255
         */
        public int green() {
            return FastColor.ARGB32.green(color);
        }

        /**
         * Returns the blue channel of the tint.
         *
         * @return the tint's blue component, 0 to 255
         */
        public int blue() {
            return FastColor.ARGB32.blue(color);
        }

        /**
         * Returns the alpha channel of the tint.
         *
         * @return the tint's alpha component, 0 to 255
         */
        public int alpha() {
            return FastColor.ARGB32.alpha(color);
        }
    }

    @Override
    protected Map<ResourceLocation, BarTextureData> prepare(
            ResourceManager resourceManager, ProfilerFiller profiler) {
        Map<ResourceLocation, JsonElement> files = new HashMap<>();
        for (Map.Entry<ResourceLocation, Resource> fileEntry :
                FILES.listMatchingResources(resourceManager).entrySet()) {
            ResourceLocation fileLocation = fileEntry.getKey();
            try (BufferedReader reader =
                    new BufferedReader(
                            new InputStreamReader(
                                    fileEntry.getValue().open(), StandardCharsets.UTF_8))) {
                JsonElement root = GSON.fromJson(reader, JsonElement.class);
                if (root != null) {
                    files.put(fileLocation, root);
                }
            } catch (IOException | JsonParseException e) {
                SomeStacksCommon.LOGGER.warn(
                        "Failed to process file {}: {}", fileLocation, e.getMessage());
            }
        }
        return parseMappings(files);
    }

    /**
     * Parses mapping files, keyed by file location, into item mappings. Files are read in location
     * order, so when two files map one item the later location wins on every reload. A file that is
     * not a JSON object, and a malformed entry, is logged and skipped without affecting the rest.
     * Public so headless GameTests can check these rules, whose reload entry point reads client
     * resource packs.
     *
     * @param files each mapping file's parsed content, keyed by its location
     * @return the mappings by item id, automatic tints not yet derived
     */
    public static Map<ResourceLocation, BarTextureData> parseMappings(
            Map<ResourceLocation, JsonElement> files) {
        Map<ResourceLocation, BarTextureData> configMap = new HashMap<>();
        for (Map.Entry<ResourceLocation, JsonElement> file : new TreeMap<>(files).entrySet()) {
            ResourceLocation fileLocation = file.getKey();
            if (!(file.getValue() instanceof JsonObject root)) {
                SomeStacksCommon.LOGGER.warn(
                        "Skipping bar mapping file {}: not a JSON object", fileLocation);
                continue;
            }

            for (Map.Entry<String, JsonElement> entry : root.entrySet()) {
                String key = entry.getKey();
                if (key.startsWith(COMMENT_PREFIX)) continue;

                ResourceLocation itemLoc = ResourceLocation.tryParse(key);
                if (itemLoc == null) {
                    SomeStacksCommon.LOGGER.warn(
                            "Skipping bar mapping '{}' in {}: not an item id", key, fileLocation);
                    continue;
                }
                DataResult<BarTextureData> data =
                        ENTRY_CODEC.parse(JsonOps.INSTANCE, entry.getValue());
                data.error()
                        .ifPresent(error ->
                                SomeStacksCommon.LOGGER.warn(
                                        "Skipping bar mapping '{}' in {}: expected a texture id, or"
                                                + " an object with an optional texture id and an"
                                                + " RRGGBB or AARRGGBB tint ({})",
                                        key,
                                        fileLocation,
                                        error.message()));
                data.result().ifPresent(mapping -> configMap.put(itemLoc, mapping));
            }
        }
        return configMap;
    }

    @Override
    protected void apply(
            Map<ResourceLocation, BarTextureData> prepared,
            ResourceManager resourceManager,
            ProfilerFiller profiler) {
        textureMap.clear();
        unmappedTints.clear();
        int notInstalled = 0;
        for (Map.Entry<ResourceLocation, BarTextureData> mapping : prepared.entrySet()) {
            // The bundled mappings cover many mods a client does not have, so absent items are
            // counted, not warned about one by one.
            if (BuiltInRegistries.ITEM.containsKey(mapping.getKey())) {
                textureMap.put(mapping.getKey(), mapping.getValue());
            } else {
                notInstalled++;
            }
        }
        SomeStacksCommon.LOGGER.info(
                "Applied {} bar texture mapping(s); skipped {} for items not installed",
                textureMap.size(),
                notInstalled);
    }

    private static int calculateTintFromItemTexture(
            ResourceLocation itemLoc, ResourceManager resourceManager) {
        try {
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
            SomeStacksCommon.LOGGER.warn("Could not auto-calculate tint for {}", itemLoc, e);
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

        ResourceLocation texturePath = SpriteSource.TEXTURE_ID_CONVERTER.idToFile(spriteName);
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
     * cached on first render, when reloaded item models and atlas sprites are ready.
     *
     * @param stack the nonempty stack drawn as a bar
     * @return the stack's bar texture with a final tint (never automatic)
     */
    public static BarTextureData getTexture(ItemStack stack) {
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
