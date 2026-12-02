package com.github.crittscott.somestacks.renderconfig;

import javax.annotation.Nullable;

/**
 * How a stored item is drawn inside its cell. The string ids are the stable form: they appear in
 * override JSON, the measured cache, and {@code ss item} commands, so they outrank the constant
 * names.
 */
public enum RenderMode {
    /** {@code 2d}: the item's flat art drawn onto the faces of its cell. */
    TWO_D("2d"),
    /** {@code 3d}: the item's ordinary model. */
    THREE_D("3d"),
    /** {@code block}: a block item drawn as its own block. */
    BLOCK("block"),
    /** {@code gui}: the item's inventory look. */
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
