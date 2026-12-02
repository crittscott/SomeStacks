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

    /** The item drawn by vanilla's FIXED item display, id {@code 3d}. */
    THREE_D("3d"),

    /**
     * A block item drawn as its block's default state, id {@code block}; items that are not block
     * items, and blocks that do not render as a model, fall back to the FIXED item display.
     */
    BLOCK("block"),

    /** The item drawn by vanilla's GUI item display, as inventories show it, id {@code gui}. */
    GUI("gui");

    private final String id;

    RenderMode(String id) {
        this.id = id;
    }

    /**
     * The stable string form of this mode.
     *
     * @return the id used in override JSON, the measured cache, and commands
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
