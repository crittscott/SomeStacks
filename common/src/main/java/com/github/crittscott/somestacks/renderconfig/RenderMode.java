package com.github.crittscott.somestacks.renderconfig;

import javax.annotation.Nullable;

/**
 * How a stored item is drawn inside its cell. The string ids are the stable form: they appear in
 * override JSON, the measured cache, and {@code ss item} commands, so they outrank the constant
 * names.
 */
public enum RenderMode {
    /** Flat item art drawn onto the faces of a cube. */
    TWO_D("2d"),
    /** The item model drawn by Minecraft's FIXED item renderer. */
    THREE_D("3d"),
    /** A block item drawn as its block's state, falling back to {@link #THREE_D} otherwise. */
    BLOCK("block"),
    /** The item model drawn as the inventory renderer shows it. */
    GUI("gui");

    private final String id;

    RenderMode(String id) {
        this.id = id;
    }

    /** {@return the mode's stable string id} */
    public String getId() {
        return id;
    }

    /**
     * The mode with this id, or null when the id names none.
     *
     * @param s the string id to look up, matched exactly
     * @return the matching mode, or null when the id names none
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
