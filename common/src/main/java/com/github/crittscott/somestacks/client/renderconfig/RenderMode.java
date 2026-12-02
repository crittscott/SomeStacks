package com.github.crittscott.somestacks.client.renderconfig;

import javax.annotation.Nullable;

/**
 * How a stored item is drawn inside its cell. The string ids are the stable form: they appear in
 * override JSON and in {@code ss item} commands, so they outrank the constant names.
 */
public enum RenderMode {
    /** Flat item art projected onto the visible faces of a small background cube. */
    TWO_D("2d"),

    /** The item as Minecraft's item renderer draws it in the FIXED display context. */
    THREE_D("3d"),

    /**
     * The block item's default block state, drawn by the block renderer. A block item whose block
     * has no model form, or whose block failed to draw before, is drawn as {@link #THREE_D}; an
     * item that is not a block item draws nothing.
     */
    BLOCK("block"),

    /** The item in the GUI display context, turned to face as a FIXED display does. */
    GUI("gui");

    private final String id;

    RenderMode(String id) {
        this.id = id;
    }

    /**
     * The stable id used in override JSON and in {@code ss item} commands.
     *
     * @return this mode's id, such as {@code 2d}
     */
    public String getId() {
        return id;
    }

    /**
     * The mode with this id, or null when the id names none.
     *
     * @param s the id to look up, matched exactly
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
