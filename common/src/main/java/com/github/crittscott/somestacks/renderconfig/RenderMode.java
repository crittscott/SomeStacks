package com.github.crittscott.somestacks.renderconfig;

import javax.annotation.Nullable;

/**
 * How a stored item is drawn inside its cell. The string ids are the stable form: they appear in
 * override JSON, the measured cache, and {@code ss item} commands, so they outrank the constant
 * names.
 */
public enum RenderMode {
    /** Flat item art projected onto the visible faces of a small background cube. */
    TWO_D("2d"),
    /** The item model as drawn in the FIXED display context. */
    THREE_D("3d"),
    /** The item's block form, drawn by the block renderer. */
    BLOCK("block"),
    /** The item model as drawn in the GUI display context, turned to face as a FIXED display. */
    GUI("gui");

    private final String id;

    RenderMode(String id) {
        this.id = id;
    }

    /**
     * Returns the stable string id of this mode.
     *
     * @return the id used in override JSON, the measured cache, and commands
     */
    public String getId() {
        return id;
    }

    /**
     * The mode with this id, or null when the id names none.
     *
     * @param s the id to look up, matched exactly
     * @return the mode with id {@code s}, or null when there is none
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
