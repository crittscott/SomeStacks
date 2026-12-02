package com.github.crittscott.somestacks.util;

import net.minecraft.core.Direction;

/** Normalization and display conversion for block and item quarter-turn rotations. */
public final class QuarterTurns {
    /** The number of quarter turns in a full turn; normalized rotations range below it. */
    public static final int COUNT = 4;

    /** The angle of one quarter turn in degrees. */
    public static final int DEGREES_PER_TURN = 90;

    private QuarterTurns() {}

    /**
     * Reduces a rotation to its equivalent within one full turn.
     *
     * @param turns a rotation in quarter turns; any integer
     * @return the equivalent rotation, from 0 to {@link #COUNT} - 1
     */
    public static int normalize(int turns) {
        return Math.floorMod(turns, COUNT);
    }

    /**
     * The rotation one quarter turn further.
     *
     * @param turns a rotation in quarter turns; any integer
     * @return the normalized rotation after {@code turns}
     */
    public static int next(int turns) {
        return normalize(turns + 1);
    }

    /**
     * The rotation that undoes {@code turns}.
     *
     * @param turns a rotation in quarter turns; any integer
     * @return the normalized opposite rotation
     */
    public static int inverse(int turns) {
        return normalize(-turns);
    }

    /**
     * A rotation's angle in degrees, for display.
     *
     * @param turns a rotation in quarter turns; any integer
     * @return the normalized rotation's angle: 0, 90, 180, or 270
     */
    public static int degrees(int turns) {
        return normalize(turns) * DEGREES_PER_TURN;
    }

    /**
     * Maps the grid's counterclockwise quarter turns to a horizontal block-state facing.
     *
     * @param turns the counterclockwise quarter turns; any integer
     * @return the facing: north for none, then west, south, and east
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
     * @return the normalized quarter turns for that facing
     * @throws IllegalArgumentException if {@code direction} is not horizontal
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
