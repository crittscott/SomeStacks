package com.github.crittscott.somestacks.util;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Coordinate conversion, rotation, and cell boxes for a regular cubic item grid. */
public final class CubeGrid {
    /** Number of distinct quarter-turn rotations; rotation values are taken modulo this. */
    public static final int ROTATIONS = 4;

    /** Degrees in one rotation step. */
    public static final int DEGREES_PER_ROTATION = 90;

    private final int edge;
    private final int layerSize;
    private final int cells;
    private final int maxCoord;
    private final AABB[] localBoxes;
    private final VoxelShape[] localShapes;
    private final int[][] rotatedIndices;

    /**
     * Builds an {@code edge}-cubed grid of cells {@code cellPixels} wide, where {@code starts}
     * gives one pixel offset per axis cell (shared by x, y, and z), and precomputes every cell's
     * box, shape, and rotated index.
     *
     * @param edge the number of cells along each axis
     * @param cellPixels the width of one cell in model pixels (1/16 of a block)
     * @param starts the pixel offset of each cell along an axis, {@code edge} values
     */
    public CubeGrid(int edge, double cellPixels, int... starts) {
        this.edge = edge;
        this.layerSize = edge * edge;
        this.cells = layerSize * edge;
        this.maxCoord = edge - 1;
        this.localBoxes = new AABB[cells];
        this.localShapes = new VoxelShape[cells];
        this.rotatedIndices = new int[ROTATIONS][cells];
        for (int y = 0; y < edge; y++) {
            for (int z = 0; z < edge; z++) {
                for (int x = 0; x < edge; x++) {
                    int index = indexFromXYZ(x, y, z);
                    for (int rotation = 0; rotation < rotatedIndices.length; rotation++) {
                        int[] visual = rotateXYZ(x, y, z, rotation);
                        rotatedIndices[rotation][index] =
                                indexFromXYZ(visual[0], visual[1], visual[2]);
                    }
                    double minX = starts[x] / 16.0;
                    double minY = starts[y] / 16.0;
                    double minZ = starts[z] / 16.0;
                    double size = cellPixels / 16.0;
                    localBoxes[index] =
                            new AABB(minX, minY, minZ, minX + size, minY + size, minZ + size);
                    localShapes[index] =
                            Shapes.box(minX, minY, minZ, minX + size, minY + size, minZ + size);
                }
            }
        }
    }

    /**
     * Converts a bottom-up slot index to its x, y, z coordinates.
     *
     * @param index the slot index, from 0 to the grid's cell count - 1
     * @return a new array of {@code {x, y, z}}
     */
    public int[] xyzFromIndex(int index) {
        int y = index / layerSize;
        int remainder = index % layerSize;
        int z = remainder / edge;
        int x = remainder % edge;
        return new int[] {x, y, z};
    }

    /**
     * Rotates grid coordinates counterclockwise in quarter turns when viewed from above.
     *
     * @param x the X coordinate, 0 to edge - 1
     * @param y the Y coordinate, which rotation leaves unchanged
     * @param z the Z coordinate, 0 to edge - 1
     * @param rotation the number of quarter turns; any value, taken modulo {@link #ROTATIONS}
     * @return a new array of the rotated {@code {x, y, z}}
     */
    public int[] rotateXYZ(int x, int y, int z, int rotation) {
        return switch (rotationIndex(rotation)) {
            case 0 -> new int[] {x, y, z};
            case 1 -> new int[] {z, y, maxCoord - x};
            case 2 -> new int[] {maxCoord - x, y, maxCoord - z};
            case 3 -> new int[] {maxCoord - z, y, x};
            default -> throw new IllegalStateException();
        };
    }

    /**
     * Maps a stored cell to its visual index without allocating coordinates.
     *
     * @param storageIndex the cell's storage slot index
     * @param rotation the layout rotation in quarter turns, taken modulo {@link #ROTATIONS}
     * @return the index of the cell position the stored cell is shown at
     */
    public int visualIndex(int storageIndex, int rotation) {
        return rotatedIndices[rotationIndex(rotation)][storageIndex];
    }

    /**
     * Returns the cached block-local bounds for one stored cell at the given layout rotation.
     *
     * @param storageIndex the cell's storage slot index
     * @param rotation the layout rotation in quarter turns, taken modulo {@link #ROTATIONS}
     * @return the cell's bounds in block units (0 to 1)
     */
    public AABB localBox(int storageIndex, int rotation) {
        return localBoxes[visualIndex(storageIndex, rotation)];
    }

    /**
     * Returns the cached block-local shape for one stored cell at the given layout rotation.
     *
     * @param storageIndex the cell's storage slot index
     * @param rotation the layout rotation in quarter turns, taken modulo {@link #ROTATIONS}
     * @return the cell's cached collision shape
     */
    public VoxelShape localShape(int storageIndex, int rotation) {
        return localShapes[visualIndex(storageIndex, rotation)];
    }

    private static int rotationIndex(int rotation) {
        return Math.floorMod(rotation, ROTATIONS);
    }

    private int indexFromXYZ(int x, int y, int z) {
        return y * layerSize + z * edge + x;
    }
}
