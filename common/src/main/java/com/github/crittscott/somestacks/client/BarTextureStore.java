package com.github.crittscott.somestacks.client;

import com.github.crittscott.somestacks.SomeStacksCommon;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.atlas.SpriteSource;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.FastColor;
import net.minecraft.util.RandomSource;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

import java.io.IOException;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

import javax.annotation.Nullable;

/**
 * What each item's bar looks like, loaded from {@code assets/<namespace>/textures/bars/*.json} and
 * reloaded with the resource packs. A mapping names a texture and an optional tint; an item no
 * mapping covers falls back to the base ingot texture with a tint derived from the sprite and tint
 * the item draws with.
 *
 * <p>This is client resource data and is never synchronized, so two players may see the same bar
 * differently if their resource packs differ.
 */
public class BarTextureStore extends SimpleJsonResourceReloadListener {
    private static final Map<ResourceLocation, BarTextureData> textureMap = new HashMap<>();

    /** Resolved mappings and automatic tints, held per item until resource reload. */
    private static final IdentityHashMap<Item, BarTextureData> resolvedTextures =
            new IdentityHashMap<>();

    private static final ResourceLocation DEFAULT_TEXTURE =
            new ResourceLocation(SomeStacksCommon.MODID, "block/minecraft/base_ingot");

    /** Mapping files: {@code assets/<namespace>/textures/bars/**.json}. */
    private static final String DIRECTORY = "textures/bars";

    private static final FileToIdConverter FILES = FileToIdConverter.json(DIRECTORY);
    private static final int OPAQUE_ALPHA_THRESHOLD = 127;
    private static final int MAX_CHANNEL = 255;
    private static final float BRIGHTEN_FACTOR = 0.1f;

    private static final Codec<Integer> COLOR_CODEC =
            Codec.STRING.comapFlatMap(
                    value -> {
                        Integer color = parseColor(value);
                        return color == null
                                ? DataResult.error(() -> "Invalid color: " + value)
                                : DataResult.success(color);
                    },
                    color -> String.format("#%08X", color));

    // optionalFieldOf in this DataFixerUpper treats a present but malformed value as absent, which
    // would turn {"tint":"nope"} into automatic tinting. Each field is therefore read raw and
    // parsed with its own codec, so a bad value rejects the entry and an absent one keeps its
    // default. Mappings are only ever read, so the codec does not encode.
    private static final Codec<BarTextureData> OBJECT_CODEC =
            RecordCodecBuilder.<RawObject>create(instance ->
                            instance.group(
                                            Codec.PASSTHROUGH
                                                    .optionalFieldOf("texture")
                                                    .forGetter(RawObject::texture),
                                            Codec.PASSTHROUGH
                                                    .optionalFieldOf("tint")
                                                    .forGetter(RawObject::tint))
                                    .apply(instance, RawObject::new))
                    .flatXmap(
                            BarTextureStore::parseObject,
                            data -> DataResult.error(() -> "Bar mappings are not encoded"));

    /** An object mapping's fields as written, before each is parsed. */
    private record RawObject(Optional<Dynamic<?>> texture, Optional<Dynamic<?>> tint) {}

    private static DataResult<BarTextureData> parseObject(RawObject raw) {
        DataResult<ResourceLocation> texture =
                raw.texture()
                        .map(ResourceLocation.CODEC::parse)
                        .orElseGet(() -> DataResult.success(DEFAULT_TEXTURE));
        return texture.flatMap(id ->
                raw.tint()
                        .map(tint ->
                                COLOR_CODEC
                                        .parse(tint)
                                        .map(color -> BarTextureData.tinted(id, color)))
                        .orElseGet(() -> DataResult.success(BarTextureData.auto(id))));
    }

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
     */
    public record BarTextureData(ResourceLocation texture, int color, boolean autoTint) {
        /** Opaque white, the ARGB tint that leaves the texture's colors unchanged. */
        public static final int WHITE = 0xFFFFFFFF;

        /**
         * Creates a mapping whose tint will be derived from the sprite and tint the item draws
         * with.
         *
         * @param texture the bar texture id
         * @return an auto-tinted mapping whose color is {@link #WHITE} until the tint is derived
         */
        public static BarTextureData auto(ResourceLocation texture) {
            return new BarTextureData(texture, WHITE, true);
        }

        /**
         * Creates a mapping with its final authored or computed tint.
         *
         * @param texture the bar texture id
         * @param color the ARGB tint; {@link #WHITE} draws the texture untinted
         * @return a mapping that is not automatically tinted
         */
        public static BarTextureData tinted(ResourceLocation texture, int color) {
            return new BarTextureData(texture, color, false);
        }

        /**
         * Returns the tint's red channel.
         *
         * @return the red channel, 0 to 255
         */
        public int red() {
            return FastColor.ARGB32.red(color);
        }

        /**
         * Returns the tint's green channel.
         *
         * @return the green channel, 0 to 255
         */
        public int green() {
            return FastColor.ARGB32.green(color);
        }

        /**
         * Returns the tint's blue channel.
         *
         * @return the blue channel, 0 to 255
         */
        public int blue() {
            return FastColor.ARGB32.blue(color);
        }

        /**
         * Returns the tint's alpha channel.
         *
         * @return the alpha channel, 0 to 255
         */
        public int alpha() {
            return FastColor.ARGB32.alpha(color);
        }
    }

    /** Creates the reload listener that reads mapping files from {@code textures/bars}. */
    public BarTextureStore() {
        super(new Gson(), DIRECTORY);
    }

    /**
     * Parses mapping files, keyed by file id, into item mappings. Files are read in id order, so
     * when two files map one item the later id wins on every reload. A file that is not an object,
     * and an entry that is malformed, is logged and skipped without affecting the rest. Public so
     * headless GameTests can check the parsing rules without a client.
     *
     * @param prepared the loaded JSON files, keyed by file id relative to {@code textures/bars}
     * @return the valid mappings keyed by item id; empty when no file holds a valid entry
     */
    public static Map<ResourceLocation, BarTextureData> parseMappings(
            Map<ResourceLocation, JsonElement> prepared) {
        Map<ResourceLocation, BarTextureData> configMap = new HashMap<>();
        prepared.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .forEach(fileEntry -> {
                    ResourceLocation source = FILES.idToFile(fileEntry.getKey());
                    if (!fileEntry.getValue().isJsonObject()) {
                        SomeStacksCommon.LOGGER.warn(
                                "Skipping Bar texture file {}: expected an object", source);
                        return;
                    }
                    JsonObject root = fileEntry.getValue().getAsJsonObject();
                    for (String key : root.keySet()) {
                        if (key.startsWith("_comment")) continue;
                        ResourceLocation itemLoc = ResourceLocation.tryParse(key);
                        if (itemLoc == null) {
                            SomeStacksCommon.LOGGER.warn(
                                    "Invalid Bar texture mapping for '{}' in {}: not an item id",
                                    key,
                                    source);
                            continue;
                        }
                        DataResult<BarTextureData> data =
                                ENTRY_CODEC.parse(JsonOps.INSTANCE, root.get(key));
                        data.error()
                                .ifPresent(error ->
                                        SomeStacksCommon.LOGGER.warn(
                                                "Invalid Bar texture mapping for '{}' in {}:"
                                                        + " expected a texture id, or an object"
                                                        + " with an optional texture id and an"
                                                        + " optional RRGGBB or AARRGGBB tint ({})",
                                                key,
                                                source,
                                                error.message()));
                        data.result().ifPresent(mapping -> configMap.put(itemLoc, mapping));
                    }
                });
        return configMap;
    }

    /**
     * Installs the parsed mappings and clears every resolved bar. An auto-tinted mapping keeps its
     * request here: its tint is derived on first render, when this reload's item models and atlases
     * are certainly in place, rather than here, where nothing orders this listener after the model
     * reload.
     */
    @Override
    protected void apply(
            Map<ResourceLocation, JsonElement> prepared,
            ResourceManager resourceManager,
            ProfilerFiller profiler) {
        BarStackBER.onResourceReload();
        textureMap.clear();
        resolvedTextures.clear();
        int autoTinted = 0;
        int notInstalled = 0;

        for (Map.Entry<ResourceLocation, BarTextureData> entry :
                parseMappings(prepared).entrySet()) {
            ResourceLocation itemLoc = entry.getKey();
            BarTextureData data = entry.getValue();

            // The bundled mappings cover many mods a client does not have, so absent items are
            // counted, not warned about one by one.
            if (!BuiltInRegistries.ITEM.containsKey(itemLoc)) {
                notInstalled++;
                continue;
            }
            if (data.autoTint()) {
                autoTinted++;
            }
            textureMap.put(itemLoc, data);
        }

        SomeStacksCommon.LOGGER.info(
                "Applied {} bar texture mapping(s) ({} tinted from their item on first render);"
                        + " skipped {} for items not installed",
                textureMap.size(),
                autoTinted,
                notInstalled);
    }

    /**
     * The bar tint derived from the sprite and layer tint {@code item} draws with, or null when
     * none can be derived: the item draws no model quad, its sprite is missing or has no readable
     * source texture, or its model threw.
     */
    @Nullable
    private static Integer derivedTint(Item item, ResourceManager resourceManager) {
        try {
            ItemStack stack = new ItemStack(item);

            // Rendering multiplies a quad's sprite by its layer's tint, so the derived bar tint
            // must include both. The first quad drawn stands for the item.
            BakedQuad first = firstGuiQuad(stack);
            if (first == null) {
                return null;
            }
            Integer spriteColor = averageSpriteColor(first.getSprite(), resourceManager);
            if (spriteColor == null) {
                return null;
            }
            int layerTint =
                    first.isTinted()
                            ? ClientRenderPlatform.itemColor(stack, first.getTintIndex())
                                    | 0xFF000000
                            : BarTextureData.WHITE;
            return multiplyColors(spriteColor, layerTint);
        } catch (Exception e) {
            SomeStacksCommon.LOGGER.warn(
                    "Could not auto-calculate tint for {}", BuiltInRegistries.ITEM.getKey(item), e);
            return null;
        }
    }

    /**
     * The first quad the item draws in the GUI context, in {@link ClientRenderPlatform#quadGroups}
     * order. Null for an item whose art comes from a custom renderer rather than its model.
     */
    @Nullable
    private static BakedQuad firstGuiQuad(ItemStack stack) {
        BakedModel model = Minecraft.getInstance().getItemRenderer().getModel(stack, null, null, 0);
        RandomSource random = RandomSource.create();
        for (BakedModel pass :
                ClientRenderPlatform.renderPasses(model, stack, ItemDisplayContext.GUI)) {
            for (List<BakedQuad> group : ClientRenderPlatform.quadGroups(pass, random)) {
                if (!group.isEmpty()) {
                    return group.get(0);
                }
            }
        }
        return null;
    }

    /**
     * The average color of {@code sprite}'s source texture, or null when the sprite is missing or
     * its source texture cannot be found.
     */
    @Nullable
    private static Integer averageSpriteColor(
            TextureAtlasSprite sprite, ResourceManager resourceManager) throws IOException {
        ResourceLocation spriteName = sprite.contents().name();
        if (spriteName.equals(MissingTextureAtlasSprite.getLocation())) {
            return null;
        }

        ResourceLocation texturePath = SpriteSource.TEXTURE_ID_CONVERTER.idToFile(spriteName);
        NativeImage image = loadTextureImage(texturePath, resourceManager);
        if (image == null) {
            return null;
        }

        try {
            return analyzePixelsForTint(image);
        } finally {
            image.close();
        }
    }

    private static int multiplyColors(int left, int right) {
        return FastColor.ARGB32.multiply(left, right) | 0xFF000000;
    }

    @Nullable
    private static NativeImage loadTextureImage(
            ResourceLocation texturePath, ResourceManager resourceManager) throws IOException {
        var resource = resourceManager.getResource(texturePath);
        if (resource.isEmpty()) {
            return null;
        }

        try (var inputStream = resource.get().open()) {
            return NativeImage.read(inputStream);
        }
    }

    private static int analyzePixelsForTint(NativeImage image) {
        long sumR = 0, sumG = 0, sumB = 0;
        int count = 0;

        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                int abgr = image.getPixelRGBA(x, y);
                int a = FastColor.ABGR32.alpha(abgr);

                if (a > OPAQUE_ALPHA_THRESHOLD) {
                    int r = FastColor.ABGR32.red(abgr);
                    int g = FastColor.ABGR32.green(abgr);
                    int b = FastColor.ABGR32.blue(abgr);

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
        int brightR = (int) Math.min(MAX_CHANNEL, avgR + (MAX_CHANNEL - avgR) * BRIGHTEN_FACTOR);
        int brightG = (int) Math.min(MAX_CHANNEL, avgG + (MAX_CHANNEL - avgG) * BRIGHTEN_FACTOR);
        int brightB = (int) Math.min(MAX_CHANNEL, avgB + (MAX_CHANNEL - avgB) * BRIGHTEN_FACTOR);

        return FastColor.ARGB32.color(MAX_CHANNEL, brightR, brightG, brightB);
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
     * The bar texture for {@code stack}'s item: its mapping when one exists, with the tint derived
     * from the item when the mapping asks for that, otherwise the default bar tinted from the
     * item's own texture. Each item is resolved once, on first render, until the next reload. The
     * Bar renderer asks only for nonempty stacks.
     *
     * @param stack the nonempty stack whose item needs a bar texture
     * @return the item's bar texture and tint, never null
     */
    public static BarTextureData getTexture(ItemStack stack) {
        return resolvedTextures.computeIfAbsent(stack.getItem(), BarTextureStore::resolveTexture);
    }

    private static BarTextureData resolveTexture(Item item) {
        ResourceLocation itemLoc = BuiltInRegistries.ITEM.getKey(item);
        BarTextureData mapped = textureMap.get(itemLoc);
        if (mapped != null && !mapped.autoTint()) return mapped;

        Integer tint = derivedTint(item, Minecraft.getInstance().getResourceManager());
        return BarTextureData.tinted(
                mapped != null ? mapped.texture() : DEFAULT_TEXTURE,
                tint == null ? BarTextureData.WHITE : tint);
    }
}
