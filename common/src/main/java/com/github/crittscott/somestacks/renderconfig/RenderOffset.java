package com.github.crittscott.somestacks.renderconfig;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;

import java.util.List;

/**
 * Immutable three-axis render offset, expressed in cell widths.
 *
 * @param x the offset along the X axis, in cell widths
 * @param y the offset along the Y axis, in cell widths
 * @param z the offset along the Z axis, in cell widths
 */
public record RenderOffset(float x, float y, float z) {
    /** No offset on any axis. */
    public static final RenderOffset ZERO = new RenderOffset(0.0f, 0.0f, 0.0f);

    /**
     * Encodes an offset as a three-element list; decoding rejects other lengths and components
     * outside the offset bounds.
     */
    public static final Codec<RenderOffset> CODEC =
            Codec.floatRange(OverrideJsonCodec.MIN_OFFSET, OverrideJsonCodec.MAX_OFFSET)
                    .listOf()
                    .comapFlatMap(
                            values ->
                                    values.size() == 3
                                            ? DataResult.success(
                                                    new RenderOffset(
                                                            values.get(0),
                                                            values.get(1),
                                                            values.get(2)))
                                            : DataResult.error(() ->
                                                    "Expected 3 offset components, found "
                                                            + values.size()),
                            offset -> List.of(offset.x, offset.y, offset.z));

    /**
     * Whether every component is finite and within {@link OverrideJsonCodec#MIN_OFFSET} to {@link
     * OverrideJsonCodec#MAX_OFFSET} inclusive.
     *
     * @return true when the offset is within the file-format bounds
     */
    public boolean isValid() {
        return OverrideJsonCodec.inRange(
                        x, OverrideJsonCodec.MIN_OFFSET, OverrideJsonCodec.MAX_OFFSET)
                && OverrideJsonCodec.inRange(
                        y, OverrideJsonCodec.MIN_OFFSET, OverrideJsonCodec.MAX_OFFSET)
                && OverrideJsonCodec.inRange(
                        z, OverrideJsonCodec.MIN_OFFSET, OverrideJsonCodec.MAX_OFFSET);
    }
}
