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
     * @param cellPixels the width of one cell in model pixels
     * @param starts each cell's start in model pixels along an axis, one per cell index from 0 to
     *     {@code edge - 1}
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
     * The number of cells along each axis.
     *
     * @return the grid's edge length in cells
     */
    public int edge() {
        return edge;
    }

    /**
     * The number of cells in one horizontal layer.
     *
     * @return {@link #edge()} squared
     */
    public int layerSize() {
        return layerSize;
    }

    /**
     * The number of cells in the whole grid.
     *
     * @return {@link #edge()} cubed
     */
    public int cells() {
        return cells;
    }

    /**
     * Converts a bottom-up slot index to its x, y, z coordinates.
     *
     * @param index the slot index, from 0 to {@link #cells()} - 1
     * @return a new array of {@code {x, y, z}}, each from 0 to {@link #edge()} - 1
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
     * @param x the cell's X coordinate, from 0 to {@link #edge()} - 1
     * @param y the cell's layer; rotation leaves it unchanged
     * @param z the cell's Z coordinate, from 0 to {@link #edge()} - 1
     * @param rotation the number of counterclockwise quarter turns; any integer, taken modulo 4
     * @return a new array of the rotated {@code {x, y, z}}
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
     * @param storageIndex the cell's storage index, from 0 to {@link #cells()} - 1
     * @param rotation the layout rotation in counterclockwise quarter turns; any integer, taken
     *     modulo 4
     * @param blockPos the block holding the grid
     * @return the cell's bounds in world coordinates
     */
    public AABB worldBox(int storageIndex, int rotation, BlockPos blockPos) {
        return localBox(storageIndex, rotation)
                .move(blockPos.getX(), blockPos.getY(), blockPos.getZ());
    }

    /**
     * Returns the cached block-local bounds for one stored cell at the given layout rotation.
     *
     * @param storageIndex the cell's storage index, from 0 to {@link #cells()} - 1
     * @param rotation the layout rotation in counterclockwise quarter turns; any integer, taken
     *     modulo 4
     * @return the bounds of the cell the stored cell appears in, in blocks from the block's minimum
     *     corner
     */
    public AABB localBox(int storageIndex, int rotation) {
        return localBoxes[rotatedIndices[QuarterTurns.normalize(rotation)][storageIndex]];
    }

    /**
     * The cached block-local voxel shape of one stored cell at the given layout rotation.
     *
     * @param storageIndex the cell's storage index, from 0 to {@link #cells()} - 1
     * @param rotation the layout rotation in counterclockwise quarter turns; any integer, taken
     *     modulo 4
     * @return the shape of the cell the stored cell appears in, in block-local coordinates
     */
    public VoxelShape localShape(int storageIndex, int rotation) {
        return localShapes[rotatedIndices[QuarterTurns.normalize(rotation)][storageIndex]];
    }

    private int indexFromXYZ(int x, int y, int z) {
        return y * layerSize + z * edge + x;
    }
}
