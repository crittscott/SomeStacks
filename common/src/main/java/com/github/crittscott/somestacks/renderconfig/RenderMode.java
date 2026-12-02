package com.github.crittscott.somestacks.renderconfig;

import javax.annotation.Nullable;

/**
 * How a stored item is drawn inside its cell. The string ids are the stable form: they appear in
 * override JSON, the measured cache, and {@code ss item} commands, so they outrank the constant
 * names.
 */
public enum RenderMode {
    /** Flat item art. */
    TWO_D("2d"),
    /** The item drawn by the fixed-display item renderer. */
    THREE_D("3d"),
    /** A block item drawn as its block state, or as {@link #THREE_D} for other items. */
    BLOCK("block"),
    /** The item drawn by the inventory item renderer. */
    GUI("gui");

    private final String id;

    RenderMode(String id) {
        this.id = id;
    }

    /**
     * The stable string id used in override JSON, the measured cache, and commands.
     *
     * @return this mode's id
     */
    public String getId() {
        return id;
    }

    /**
     * The mode with this id, or null when the id names none.
     *
     * @param s the id to look up, matched exactly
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
