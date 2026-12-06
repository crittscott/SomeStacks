package com.github.crittscott.somestacks.util;

import net.minecraft.core.Direction;

/** Normalization and display conversion for block and item quarter-turn rotations. */
public final class QuarterTurns {
    /** The number of distinct quarter-turn rotations. */
    public static final int COUNT = 4;

    /** The angle of one quarter turn in degrees. */
    public static final int DEGREES_PER_TURN = 90;

    private QuarterTurns() {}

    /**
     * Reduces a quarter-turn count to its canonical range.
     *
     * @param turns any number of quarter turns, possibly negative
     * @return the equivalent count from 0 to {@link #COUNT} - 1
     */
    public static int normalize(int turns) {
        return Math.floorMod(turns, COUNT);
    }

    /**
     * Advances a rotation by one quarter turn.
     *
     * @param turns the current quarter turns
     * @return the normalized rotation one quarter turn further
     */
    public static int next(int turns) {
        return normalize(turns + 1);
    }

    /**
     * Returns the rotation that undoes {@code turns}.
     *
     * @param turns the rotation to undo
     * @return the normalized opposite rotation
     */
    public static int inverse(int turns) {
        return normalize(-turns);
    }

    /**
     * Converts a quarter-turn count to degrees.
     *
     * @param turns the quarter turns, normalized first
     * @return 0, 90, 180, or 270
     */
    public static int degrees(int turns) {
        return normalize(turns) * DEGREES_PER_TURN;
    }

    /**
     * Maps the grid's counterclockwise quarter turns to a horizontal block-state facing.
     *
     * @param turns the counterclockwise quarter turns; any value, normalized modulo four
     * @return north for no turn, then west, south, and east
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
     * @param direction a horizontal direction
     * @return the normalized quarter turns that map to {@code direction}
     * @throws IllegalArgumentException if {@code direction} is up or down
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
