package com.github.crittscott.somestacks.util;

import net.minecraft.core.Direction;

/** Normalization and display conversion for block and item quarter-turn rotations. */
public final class QuarterTurns {
    /** Distinct quarter-turn rotations; turn counts are normalized modulo this. */
    public static final int COUNT = 4;

    /** Degrees in one quarter turn. */
    public static final int DEGREES_PER_TURN = 90;

    private QuarterTurns() {}

    /**
     * Reduces a turn count to its canonical range.
     *
     * @param turns any number of quarter turns, negative included
     * @return the equivalent count from 0 to {@link #COUNT} - 1
     */
    public static int normalize(int turns) {
        return Math.floorMod(turns, COUNT);
    }

    /**
     * The rotation one quarter turn further on.
     *
     * @param turns the current rotation in quarter turns
     * @return the next rotation, from 0 to {@link #COUNT} - 1
     */
    public static int next(int turns) {
        return normalize(turns + 1);
    }

    /**
     * The rotation that undoes {@code turns}.
     *
     * @param turns a rotation in quarter turns
     * @return the inverse rotation, from 0 to {@link #COUNT} - 1
     */
    public static int inverse(int turns) {
        return normalize(-turns);
    }

    /**
     * A rotation in degrees, for display.
     *
     * @param turns a rotation in quarter turns
     * @return 0, 90, 180, or 270
     */
    public static int degrees(int turns) {
        return normalize(turns) * DEGREES_PER_TURN;
    }

    /**
     * Maps the grid's counterclockwise quarter turns to a horizontal block-state facing.
     *
     * @param turns a rotation in quarter turns, normalized before mapping
     * @return the facing, {@code NORTH} for no rotation
     */
    public static Direction toDirection(int turns) {
        return switch (normalize(turns)) {
            case 0 -> Direction.NORTH;
            case 1 -> Direction.WEST;
            case 2 -> Direction.SOUTH;
            case 3 -> Direction.EAST;
            default -> throw new IllegalStateException();
        };
    }

    /**
     * Inverse of {@link #toDirection(int)}.
     *
     * @param direction a horizontal facing
     * @return the rotation in quarter turns, from 0 to {@link #COUNT} - 1
     * @throws IllegalArgumentException if {@code direction} is vertical
     */
    public static int fromDirection(Direction direction) {
        return switch (direction) {
            case NORTH -> 0;
            case WEST -> 1;
            case SOUTH -> 2;
            case EAST -> 3;
            default ->
                    throw new IllegalArgumentException("Direction is not horizontal: " + direction);
        };
    }
}
