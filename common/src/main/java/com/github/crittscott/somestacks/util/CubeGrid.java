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
     * @param edge the number of cells along each axis
     * @param cellPixels the width of one cell, in model pixels
     * @param starts each cell's start along an axis, in model pixels, indexed by coordinate; at
     *     least {@code edge} values
     */
    public CubeGrid(int edge, double cellPixels, int... starts) {
        this.edge = edge;
        this.layerSize = edge * edge;
        this.cells = layerSize * edge;
        this.maxCoord = edge - 1;
        this.localBoxes = new AABB[cells];
        this.localShapes = new VoxelShape[cells];
        this.rotatedIndices = new int[QuarterTurns.COUNT][cells];
        for (int y = 0; y < edge; y++) {
            for (int z = 0; z < edge; z++) {
                for (int x = 0; x < edge; x++) {
                    int index = indexFromXYZ(x, y, z);
                    for (int rotation = 0; rotation < rotatedIndices.length; rotation++) {
                        int[] visual = rotateXYZ(x, y, z, rotation);
                        rotatedIndices[rotation][index] =
                                indexFromXYZ(visual[0], visual[1], visual[2]);
                    }
                    localShapes[index] =
                            Block.box(
                                    starts[x],
                                    starts[y],
                                    starts[z],
                                    starts[x] + cellPixels,
                                    starts[y] + cellPixels,
                                    starts[z] + cellPixels);
                    localBoxes[index] = localShapes[index].bounds();
                }
            }
        }
    }

    /** {@return the number of cells along each axis} */
    public int edge() {
        return edge;
    }

    /** {@return the number of cells in one horizontal layer} */
    public int layerSize() {
        return layerSize;
    }

    /** {@return the total number of cells in the grid} */
    public int cells() {
        return cells;
    }

    /**
     * Converts a bottom-up slot index to its x, y, z coordinates.
     *
     * @param index the slot index, from 0 to {@link #cells()} minus one
     * @return a new three-element array holding x, y, and z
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
     * @param x the cell's x coordinate
     * @param y the cell's y coordinate, unchanged by rotation
     * @param z the cell's z coordinate
     * @param rotation the number of quarter turns; any value, normalized to 0 through 3
     * @return a new three-element array holding the rotated x, y, and z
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
     * @param storageIndex the stored cell's slot index
     * @param rotation the layout rotation in quarter turns
     * @param blockPos the position of the block holding the cell
     * @return the cell's box in world coordinates
     */
    public AABB worldBox(int storageIndex, int rotation, BlockPos blockPos) {
        return localBox(storageIndex, rotation)
                .move(blockPos.getX(), blockPos.getY(), blockPos.getZ());
    }

    /**
     * Returns the cached block-local bounds for one stored cell at the given layout rotation.
     *
     * @param storageIndex the stored cell's slot index
     * @param rotation the layout rotation in quarter turns
     * @return the cell's cached box in block-local coordinates
     */
    public AABB localBox(int storageIndex, int rotation) {
        return localBoxes[rotatedIndices[QuarterTurns.normalize(rotation)][storageIndex]];
    }

    /**
     * The cached block-local voxel shape of one stored cell at the given layout rotation.
     *
     * @param storageIndex the stored cell's slot index
     * @param rotation the layout rotation in quarter turns
     * @return the cell's cached shape in block-local coordinates
     */
    public VoxelShape localShape(int storageIndex, int rotation) {
        return localShapes[rotatedIndices[QuarterTurns.normalize(rotation)][storageIndex]];
    }

    private int indexFromXYZ(int x, int y, int z) {
        return y * layerSize + z * edge + x;
    }
}
