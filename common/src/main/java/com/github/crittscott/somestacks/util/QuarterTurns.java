package com.github.crittscott.somestacks.util;

import net.minecraft.core.Direction;

/** Normalization and display conversion for block and item quarter-turn rotations. */
public final class QuarterTurns {
    /** Quarter turns in a full rotation. */
    public static final int COUNT = 4;

    /** Degrees in one quarter turn. */
    public static final int DEGREES_PER_TURN = 90;

    private QuarterTurns() {}

    /**
     * Reduces a rotation to its canonical range.
     *
     * @param turns any number of quarter turns, negative included
     * @return the equivalent rotation, 0 to 3
     */
    public static int normalize(int turns) {
        return Math.floorMod(turns, COUNT);
    }

    /**
     * The rotation one quarter turn further.
     *
     * @param turns a rotation in quarter turns
     * @return the next rotation, 0 to 3
     */
    public static int next(int turns) {
        return normalize(turns + 1);
    }

    /**
     * The rotation that undoes {@code turns}.
     *
     * @param turns a rotation in quarter turns
     * @return the inverse rotation, 0 to 3
     */
    public static int inverse(int turns) {
        return normalize(-turns);
    }

    /**
     * A rotation in degrees.
     *
     * @param turns a rotation in quarter turns
     * @return the normalized rotation in degrees: 0, 90, 180, or 270
     */
    public static int degrees(int turns) {
        return normalize(turns) * DEGREES_PER_TURN;
    }

    /**
     * Maps the grid's counterclockwise quarter turns to a horizontal block-state facing.
     *
     * @param turns a rotation in quarter turns
     * @return the matching horizontal facing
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
     * @param direction a block-state facing
     * @return the matching rotation in quarter turns, 0 to 3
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
