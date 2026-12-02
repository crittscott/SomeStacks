package com.github.crittscott.somestacks.client.renderconfig;

/** Immutable three-axis render offset, expressed in cell widths. */
public record RenderOffset(float x, float y, float z) {
    /** No offset on any axis. */
    public static final RenderOffset ZERO = new RenderOffset(0.0f, 0.0f, 0.0f);
}
