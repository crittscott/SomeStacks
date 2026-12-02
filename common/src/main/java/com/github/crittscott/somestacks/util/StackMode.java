package com.github.crittscott.somestacks.util;

import io.netty.buffer.ByteBuf;
import io.netty.handler.codec.DecoderException;

import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * What the placement modifier does next, as cycled by the mode gesture: place one of the three
 * stack types, or toggle a Storage pile's permanence. It is the client's selected mode and the
 * server's record of it ({@code ServerGestureState}); the client sends it in a {@code
 * GestureStatePkt} when it changes.
 *
 * <p>Toggle Permanent is a mode but not a stack type, so {@link #toBlockType()} rejects it and
 * {@link #isBlockType()} is how callers ask first. The wire id and the cycle order are explicit, so
 * the constants can be reordered freely.
 */
public enum StackMode {
    /** Place Bar stacks. */
    BAR_STACK(2, "somestacks.mode.bar_stack"),
    /** Place Singles stacks. */
    SINGLES_STACK(1, "somestacks.mode.singles_stack"),
    /** Place Storage stacks. */
    STORAGE_STACK(0, "somestacks.mode.storage_stack"),
    /** Toggle whether the targeted Storage pile is permanent instead of placing a stack. */
    TOGGLE_PERMANENT(3, "somestacks.mode.toggle_permanent");

    /** Encodes {@link #id()}; decoding an id no mode has fails. */
    public static final StreamCodec<ByteBuf, StackMode> STREAM_CODEC =
            ByteBufCodecs.idMapper(StackMode::byId, StackMode::id);

    private final int id;
    private final String translationKey;

    StackMode(int id, String translationKey) {
        this.id = id;
        this.translationKey = translationKey;
    }

    private static StackMode byId(int id) {
        for (StackMode mode : values()) {
            if (mode.id == id) {
                return mode;
            }
        }
        throw new DecoderException("Invalid stack mode: " + id);
    }

    /**
     * The lang key of this mode's player-facing name.
     *
     * @return the translation key, such as {@code somestacks.mode.bar_stack}
     */
    public String getTranslationKey() {
        return translationKey;
    }

    /**
     * The stable id this mode has in the gesture-state packet.
     *
     * @return the wire id
     */
    public int id() {
        return id;
    }

    /**
     * Whether this mode places a stack block, so {@link #toBlockType()} accepts it.
     *
     * @return true for the three stack modes, false for {@link #TOGGLE_PERMANENT}
     */
    public boolean isBlockType() {
        return this != TOGGLE_PERMANENT;
    }

    /**
     * The mode after this one in the mode gesture's cycle.
     *
     * @return the next mode, wrapping from Toggle Permanent back to Storage
     */
    public StackMode next() {
        return switch (this) {
            case STORAGE_STACK -> SINGLES_STACK;
            case SINGLES_STACK -> BAR_STACK;
            case BAR_STACK -> TOGGLE_PERMANENT;
            case TOGGLE_PERMANENT -> STORAGE_STACK;
        };
    }

    /**
     * The stack block type this mode places.
     *
     * @return the matching block type
     * @throws IllegalStateException if this mode is {@link #TOGGLE_PERMANENT}; check {@link
     *     #isBlockType()} first
     */
    public BlockType toBlockType() {
        return switch (this) {
            case STORAGE_STACK -> BlockType.STORAGE_STACK;
            case SINGLES_STACK -> BlockType.SINGLES_STACK;
            case BAR_STACK -> BlockType.BAR_STACK;
            case TOGGLE_PERMANENT ->
                    throw new IllegalStateException("TOGGLE_PERMANENT is not a block type");
        };
    }
}
