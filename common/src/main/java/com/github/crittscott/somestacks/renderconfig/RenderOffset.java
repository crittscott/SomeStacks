package com.github.crittscott.somestacks.renderconfig;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;

import java.util.List;

/**
 * Immutable three-axis render offset, expressed in cell widths.
 *
 * @param x the offset along the x axis, in cell widths
 * @param y the offset along the y axis, in cell widths
 * @param z the offset along the z axis, in cell widths
 */
public record RenderOffset(float x, float y, float z) {
    /** No offset on any axis. */
    public static final RenderOffset ZERO = new RenderOffset(0.0f, 0.0f, 0.0f);

    /**
     * An offset as a three-element list of components, each within the inclusive file-format bounds
     * of {@link OverrideJsonCodec}.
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
     * Whether every component is finite and within the file-format offset bounds.
     *
     * @return true if the offset may be written to an override file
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
