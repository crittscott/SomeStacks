package com.github.crittscott.somestacks.renderconfig;

import javax.annotation.Nullable;

/**
 * How a stored item is drawn inside its cell. The string ids are the stable form: they appear in
 * override JSON, the measured cache, and {@code ss item} commands, so they outrank the constant
 * names.
 */
public enum RenderMode {
    /** Flat item art drawn on the cell's faces. */
    TWO_D("2d"),

    /** The item model in the {@code FIXED} display context, as an item frame shows it. */
    THREE_D("3d"),

    /**
     * A block item's default block state as a block model; an item that is not a block item, or
     * whose block is not drawn by a model, is drawn as {@link #THREE_D}.
     */
    BLOCK("block"),

    /** The item model in the {@code GUI} display context, as an inventory slot shows it. */
    GUI("gui");

    private final String id;

    RenderMode(String id) {
        this.id = id;
    }

    /**
     * The mode's stable string id.
     *
     * @return the id used in override JSON, the measured cache, and commands
     */
    public String getId() {
        return id;
    }

    /**
     * The mode with this id, or null when the id names none.
     *
     * @param s the string id to look up, matched exactly
     * @return the matching mode, or null if none has that id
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
