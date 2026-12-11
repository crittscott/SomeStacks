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
 * @param mode how the item is drawn, or null when the entry leaves it to measurement
 * @param scale the item's size multiplier within its cell, or null for the default scale
 * @param offset the item's offset within its cell in cell widths, or null for no offset
 */
public record ItemRenderConfig(
        @Nullable RenderMode mode, @Nullable Float scale, @Nullable RenderOffset offset) {
    /**
     * A render mode as its string id; decoding an id that names no mode is an error naming the id.
     */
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
     * A scale, accepted only within the inclusive file-format bounds {@link
     * OverrideJsonCodec#MIN_SCALE} to {@link OverrideJsonCodec#MAX_SCALE}.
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
                                            .optionalFieldOf(OverrideJsonCodec.FIELD_MODE)
                                            .forGetter(config -> Optional.ofNullable(config.mode)),
                                    SCALE_CODEC
                                            .optionalFieldOf(OverrideJsonCodec.FIELD_SCALE)
                                            .forGetter(config -> Optional.ofNullable(config.scale)),
                                    RenderOffset.CODEC
                                            .optionalFieldOf(OverrideJsonCodec.FIELD_OFFSET)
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
