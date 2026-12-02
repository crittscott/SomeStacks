package com.github.crittscott.somestacks.renderconfig;

import javax.annotation.Nullable;

/**
 * How a stored item is drawn inside its cell. The string ids are the stable form: they appear in
 * override JSON, the measured cache, and {@code ss item} commands, so they outrank the constant
 * names.
 */
public enum RenderMode {
    /** The item's flat art, drawn on each face of the cell. */
    TWO_D("2d"),
    /** The item's model in its fixed (item frame) display context. */
    THREE_D("3d"),
    /**
     * The default state of a block item's block, drawn as a block model; other items fall back to
     * their fixed item model.
     */
    BLOCK("block"),
    /** The item's model in its GUI display context, as drawn in inventory slots. */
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
     * @param s the string id to look up, compared exactly
     * @return the mode with that id, or null when none has it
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
