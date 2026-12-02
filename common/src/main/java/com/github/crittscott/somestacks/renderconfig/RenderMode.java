package com.github.crittscott.somestacks.renderconfig;

import javax.annotation.Nullable;

/**
 * How a stored item is drawn inside its cell. The string ids are the stable form: they appear in
 * override JSON, the measured cache, and {@code ss item} commands, so they outrank the constant
 * names.
 */
public enum RenderMode {
    /** Flat item art, id {@code 2d}. */
    TWO_D("2d"),

    /** The item's FIXED-context model, id {@code 3d}. */
    THREE_D("3d"),

    /** A block item's block state, falling back to {@code 3d}; id {@code block}. */
    BLOCK("block"),

    /** The item's inventory (GUI) model, id {@code gui}. */
    GUI("gui");

    private final String id;

    RenderMode(String id) {
        this.id = id;
    }

    /**
     * The stable string id.
     *
     * @return this mode's id
     */
    public String getId() {
        return id;
    }

    /**
     * The mode with this id, or null when the id names none.
     *
     * @param s a mode id
     * @return the matching mode, or null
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
