package com.github.crittscott.somestacks.util;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Coordinate conversion, rotation, and cell boxes for a regular cubic item grid. */
public final class CubeGrid {
    private final int edge;
    private final int layerSize;
    private final int cells;
    private final int maxCoord;
    private final AABB[] localBoxes;
    private final VoxelShape[] localShapes;
    private final int[][] rotatedIndices;

    /**
     * Creates an {@code edge}-cell grid along each axis, precomputing every cell's box and shape,
     * and its index under each quarter turn. Cell width and axis starts are model pixels (16 per
     * block); {@code starts} holds one start per cell and is used on all three axes.
     *
     * @param edge cells along each axis
     * @param cellPixels the width of one cell in model pixels
     * @param starts the start of each cell along an axis in model pixels, one per cell, in
     *     coordinate order
     */
    public CubeGrid(int edge, double cellPixels, int... starts) {
        this.edge = edge;
        this.layerSize = edge * edge;
        this.cells = layerSize * edge;
        this.maxCoord = edge - 1;
        this.localBoxes = new AABB[cells];
        this.localShapes = new VoxelShape[cells];
        this.rotatedIndices = new int[4][cells];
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
                            Block.box(
                                    starts[x],
                                    starts[y],
                                    starts[z],
                                    starts[x] + cellPixels,
                                    starts[y] + cellPixels,
                                    starts[z] + cellPixels);
                }
            }
        }
    }

    /**
     * Cells along one axis of the grid.
     *
     * @return the edge length in cells
     */
    public int edge() {
        return edge;
    }

    /**
     * Cells in one horizontal layer of the grid.
     *
     * @return the edge length squared
     */
    public int layerSize() {
        return layerSize;
    }

    /**
     * Cells in the whole grid, and therefore the number of slot indexes.
     *
     * @return the edge length cubed
     */
    public int cells() {
        return cells;
    }

    /**
     * Converts a bottom-up slot index to its x, y, z coordinates.
     *
     * @param index the slot index, from 0 to {@link #cells()} - 1
     * @return a new array of x, y, and z, in that order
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
     * @param x the x coordinate
     * @param y the y coordinate, which the rotation leaves unchanged
     * @param z the z coordinate
     * @param rotation the number of counterclockwise quarter turns; any integer, normalized
     * @return a new array of the rotated x, y, and z, in that order
     */
    public int[] rotateXYZ(int x, int y, int z, int rotation) {
        return switch (QuarterTurns.normalize(rotation)) {
            case 0 -> new int[] {x, y, z};
            case 1 -> new int[] {z, y, maxCoord - x};
            case 2 -> new int[] {maxCoord - x, y, maxCoord - z};
            case 3 -> new int[] {maxCoord - z, y, x};
            default -> throw new IllegalStateException();
        };
    }

    /**
     * {@link #localBox} moved to the block at {@code blockPos}.
     *
     * @param storageIndex the cell's slot index in storage order
     * @param rotation the block's layout rotation in counterclockwise quarter turns
     * @param blockPos the position of the block holding the grid
     * @return the cell's box in world coordinates
     */
    public AABB worldBox(int storageIndex, int rotation, BlockPos blockPos) {
        return localBox(storageIndex, rotation)
                .move(blockPos.getX(), blockPos.getY(), blockPos.getZ());
    }

    /**
     * Returns the cached block-local bounds for one stored cell at the given layout rotation.
     *
     * @param storageIndex the cell's slot index in storage order
     * @param rotation the block's layout rotation in counterclockwise quarter turns
     * @return the cached box, in block coordinates from 0 to 1
     */
    public AABB localBox(int storageIndex, int rotation) {
        return localBoxes[rotatedIndices[QuarterTurns.normalize(rotation)][storageIndex]];
    }

    /**
     * The cached block-local voxel shape of one stored cell at the given layout rotation.
     *
     * @param storageIndex the cell's slot index in storage order
     * @param rotation the block's layout rotation in counterclockwise quarter turns
     * @return the cached shape, in block coordinates from 0 to 1
     */
    public VoxelShape localShape(int storageIndex, int rotation) {
        return localShapes[rotatedIndices[QuarterTurns.normalize(rotation)][storageIndex]];
    }

    private int indexFromXYZ(int x, int y, int z) {
        return y * layerSize + z * edge + x;
    }
}
