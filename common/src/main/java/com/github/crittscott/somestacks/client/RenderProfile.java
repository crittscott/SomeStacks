package com.github.crittscott.somestacks.client;

import com.github.crittscott.somestacks.renderconfig.RenderMode;
import com.github.crittscott.somestacks.renderconfig.RenderOffset;

/**
 * A complete, ready-to-render presentation for one item: the output of resolving the override
 * layers, or of measuring the item's model when no layer configures it.
 *
 * @param mode how the item is drawn in its cell
 * @param scale the size multiplier, whose meaning depends on {@code mode}; 1.0 is that mode's own
 *     size
 * @param offset the displacement within the cell, in cell widths
 */
public record RenderProfile(RenderMode mode, float scale, RenderOffset offset) {}
