package com.github.crittscott.somestacks.util;

import net.minecraft.core.Direction;

/** Normalization and display conversion for block and item quarter-turn rotations. */
public final class QuarterTurns {
    /** The number of distinct quarter turns in a full rotation. */
    public static final int COUNT = 4;

    /** The angle of one quarter turn, in degrees. */
    public static final int DEGREES_PER_TURN = 90;

    private QuarterTurns() {}

    /**
     * Reduces any number of quarter turns, including negative ones, to the equivalent turn.
     *
     * @param turns a count of quarter turns
     * @return the equivalent count from 0 to {@link #COUNT} - 1
     */
    public static int normalize(int turns) {
        return Math.floorMod(turns, COUNT);
    }

    /**
     * Advances a rotation by one quarter turn.
     *
     * @param turns a count of quarter turns
     * @return {@code turns + 1}, normalized
     */
    public static int next(int turns) {
        return normalize(turns + 1);
    }

    /**
     * Gives the rotation that undoes {@code turns}.
     *
     * @param turns a count of quarter turns
     * @return {@code -turns}, normalized
     */
    public static int inverse(int turns) {
        return normalize(-turns);
    }

    /**
     * Converts a rotation to degrees for display.
     *
     * @param turns a count of quarter turns
     * @return the normalized rotation in degrees: 0, 90, 180 or 270
     */
    public static int degrees(int turns) {
        return normalize(turns) * DEGREES_PER_TURN;
    }

    /**
     * Maps the grid's counterclockwise quarter turns to a horizontal block-state facing.
     *
     * @param turns a count of quarter turns; any value is normalized first
     * @return north for 0, then west, south and east for each further counterclockwise turn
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
     * @return the quarter turns, from 0 to 3, that {@link #toDirection(int)} maps to it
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
