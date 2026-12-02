package com.github.crittscott.somestacks.renderconfig;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.Optional;

import javax.annotation.Nullable;

/**
 * One override entry in the shared override vocabulary. Every field is optional; an entry owns an
 * item's presentation, so fields it omits take plain defaults ({@link
 * OverrideJsonCodec#DEFAULT_SCALE} and {@link RenderOffset#ZERO}) rather than measured values. An
 * omitted mode is the sole exception and is measured.
 *
 * @param mode how the item is drawn, or null to use the measured mode
 * @param scale the item's scale within its cell, or null for the default scale
 * @param offset the item's offset in cell widths, or null for no offset
 */
public record ItemRenderConfig(
        @Nullable RenderMode mode, @Nullable Float scale, @Nullable RenderOffset offset) {
    /** Codec for a {@link RenderMode} written as its string id; an unknown id is an error. */
    public static final Codec<RenderMode> MODE_CODEC =
            Codec.STRING.comapFlatMap(
                    id -> {
                        RenderMode mode = RenderMode.fromString(id);
                        return mode != null
                                ? DataResult.success(mode)
                                : DataResult.error(() -> "Unknown render mode: " + id);
                    },
                    RenderMode::getId);

    /**
     * Codec for a scale, accepting only values within {@link OverrideJsonCodec#MIN_SCALE} and
     * {@link OverrideJsonCodec#MAX_SCALE}.
     */
    public static final Codec<Float> SCALE_CODEC =
            Codec.floatRange(OverrideJsonCodec.MIN_SCALE, OverrideJsonCodec.MAX_SCALE);

    /**
     * Encodes an entry for resource, user, and cache files. Decoding is field by field in {@code
     * OverrideJsonCodec.parse}, so one bad field does not discard the rest.
     */
    public static final Codec<ItemRenderConfig> CODEC =
            RecordCodecBuilder.create(instance ->
                    instance.group(
                                    MODE_CODEC
                                            .optionalFieldOf("mode")
                                            .forGetter(config -> Optional.ofNullable(config.mode)),
                                    SCALE_CODEC
                                            .optionalFieldOf("scale")
                                            .forGetter(config -> Optional.ofNullable(config.scale)),
                                    RenderOffset.CODEC
                                            .optionalFieldOf("offset")
                                            .forGetter(
                                                    config -> Optional.ofNullable(config.offset)))
                            .apply(
                                    instance,
                                    (mode, scale, offset) ->
                                            new ItemRenderConfig(
                                                    mode.orElse(null),
                                                    scale.orElse(null),
                                                    offset.orElse(null))));
}
