package com.github.crittscott.somestacks.renderconfig;

import javax.annotation.Nullable;

/**
 * How a stored item is drawn inside its cell. The string ids are the stable form: they appear in
 * override JSON, the measured cache, and {@code ss item} commands, so they outrank the constant
 * names.
 */
public enum RenderMode {
    /** The item's flat sprite art drawn on each face of the cell; id {@code 2d}. */
    TWO_D("2d"),
    /** The item's model as it renders in an item frame; id {@code 3d}. */
    THREE_D("3d"),
    /**
     * The placed block's model, for a block item whose block renders as a model; other items fall
     * back to the item model as in {@link #THREE_D}. Id {@code block}.
     */
    BLOCK("block"),
    /** The item's model as it renders in an inventory slot; id {@code gui}. */
    GUI("gui");

    private final String id;

    RenderMode(String id) {
        this.id = id;
    }

    /**
     * The stable string id used in override JSON, the measured cache and commands.
     *
     * @return this mode's id, such as {@code 2d}
     */
    public String getId() {
        return id;
    }

    /**
     * The mode with this id, or null when the id names none.
     *
     * @param s the id to look up, matched exactly and case-sensitively
     * @return the matching mode, or null when no mode has that id
     */
    @Nullable
    public static RenderMode fromString(String s) {
        for (RenderMode mode : values()) {
            if (mode.id.equals(s)) {
                return mode;
            }
        }

        return null;
    }
}
