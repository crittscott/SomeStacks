package com.github.crittscott.somestacks.util;

import com.github.crittscott.somestacks.block.SinglesStackBE;

import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.function.IntPredicate;

import javax.annotation.Nullable;

/**
 * Geometry and slot indexing shared by Singles Stack rendering, collision, ray targeting, and
 * support.
 *
 * <p>A block contains a 4 x 4 x 4 grid indexed from the bottom layer upward and row by row within
 * each layer. Each cell is supported by the cell directly below it. At a block boundary, callers
 * supply the lower block's top-layer occupancy ({@link #seamOf}) as the supporting seam. Support
 * follows visual columns rather than storage indexes, so adjacent blocks remain aligned even when
 * rotated differently.
 */
public final class SinglesCubeIdx {
    private SinglesCubeIdx() {}

    /** Width of one cell in model pixels, shared by targeting, collision, and rendering. */
    public static final double CELL_PIXELS = 4.0;

    /** The Singles Stack's 4 x 4 x 4 cell grid, giving each cell's box at any layout rotation. */
    public static final CubeGrid GRID = new CubeGrid(4, CELL_PIXELS, 0, 4, 8, 12);

    /** Cells along one axis of the grid. */
    public static final int GRID_EDGE = GRID.edge();

    /** Cells in one layer. */
    public static final int LAYER_SIZE = GRID.layerSize();

    /** Layers in one block. */
    public static final int LAYERS = GRID_EDGE;

    /** Cells in one block, and therefore slots in one {@link SinglesStackBE}. */
    public static final int CELLS = GRID.cells();

    /** The layer a block hands items down from, and the only one that holds up the block above. */
    public static final int TOP_LAYER_Y = LAYERS - 1;

    /**
     * The seam a Singles Stack offers the one above it: whether each visual column of its top layer
     * is occupied. Live blocks and a run's staged contents both read the seam through this.
     *
     * @param lowerOccupied tests whether a local slot index of the lower block holds an item
     * @param lowerRotation the lower block's layout rotation in counterclockwise quarter turns
     * @return a test of whether a visual column of the lower block's top layer is occupied
     */
    public static IntPredicate seamOf(IntPredicate lowerOccupied, int lowerRotation) {
        return visualColumn ->
                lowerOccupied.test(
                        indexFromColumn(
                                storageColumnFromVisual(visualColumn, lowerRotation), TOP_LAYER_Y));
    }

    /**
     * Support from local slots and the lower block's top layer expressed in visual columns.
     *
     * @param index the storage slot to test
     * @param occupied whether a storage slot holds an item; consulted for layers above the bottom
     * @param blockRotation the block's layout rotation in quarter turns
     * @param seamBelow whether a visual column of the Singles Stack below holds an item in its top
     *     layer; null when there is no Singles Stack below, which grounds the bottom layer
     * @return true if the cell directly beneath {@code index} is occupied, or {@code index} is in
     *     the bottom layer with no Singles Stack below
     */
    public static boolean isSupported(
            int index, IntPredicate occupied, int blockRotation, @Nullable IntPredicate seamBelow) {
        if (index < LAYER_SIZE) {
            return seamBelow == null
                    || seamBelow.test(
                            visualColumnFromStorage(columnFromIndex(index), blockRotation));
        }
        return occupied.test(index - LAYER_SIZE);
    }

    /**
     * Returns the block-local collision shape of one stored cell.
     *
     * @param storageIndex the slot index of the stored cell
     * @param blockRotation the block's layout rotation in quarter turns
     * @return the cached shape, in block units
     */
    public static VoxelShape shapeFor(int storageIndex, int blockRotation) {
        return GRID.localShape(storageIndex, blockRotation);
    }

    /**
     * The storage column a visual column occupies under a block rotation, the inverse of {@link
     * #visualColumnFromStorage}. The four rotations form a cycle, so the inverse of {@code r} is
     * its normalized inverse.
     *
     * @param visualColumn the column index in the visual frame, within one layer
     * @param blockRotation the block's layout rotation in quarter turns
     * @return the column index in the storage frame
     */
    public static int storageColumnFromVisual(int visualColumn, int blockRotation) {
        int[] storage =
                GRID.rotateXYZ(
                        visualColumn % GRID_EDGE,
                        0,
                        visualColumn / GRID_EDGE,
                        QuarterTurns.inverse(blockRotation));
        return storage[2] * GRID_EDGE + storage[0];
    }

    /**
     * The visual column a storage column occupies under a block rotation. Rotation permutes x and z
     * but never y, so columns always map to columns and only their horizontal identity moves.
     *
     * @param storageColumn the column index in the storage frame, within one layer
     * @param blockRotation the block's layout rotation in quarter turns
     * @return the column index in the visual frame
     */
    public static int visualColumnFromStorage(int storageColumn, int blockRotation) {
        int[] visual =
                GRID.rotateXYZ(
                        storageColumn % GRID_EDGE, 0, storageColumn / GRID_EDGE, blockRotation);
        return visual[2] * GRID_EDGE + visual[0];
    }

    /**
     * The storage column of a slot, the identity a vertical shift works along.
     *
     * @param index the storage slot index
     * @return the slot's column index within a layer
     */
    public static int columnFromIndex(int index) {
        return index % LAYER_SIZE;
    }

    /**
     * The slot holding the cell at {@code y} in a storage column.
     *
     * @param storageColumn the column index within a layer, in the storage frame
     * @param y the layer index, counted from the bottom
     * @return the storage slot index
     */
    public static int indexFromColumn(int storageColumn, int y) {
        return y * LAYER_SIZE + storageColumn;
    }
}
