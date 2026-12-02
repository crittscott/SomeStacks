package com.github.crittscott.somestacks.util;

import com.github.crittscott.somestacks.block.SinglesStackBE;

import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;

/**
 * Geometry and slot indexing shared by Singles Stack rendering, collision, ray targeting, and
 * support.
 *
 * <p>A block contains a 4 x 4 x 4 grid indexed from the bottom layer upward and row by row within
 * each layer. Each cell is supported by the cell directly below it. At a block boundary, callers
 * supply the lower block's top-layer occupancy as the supporting seam. Support follows visual
 * columns rather than storage indexes, so adjacent blocks remain aligned even when rotated
 * differently.
 */
public final class SinglesCubeIdx {
    private SinglesCubeIdx() {}

    /** Cell width in model pixels, shared by targeting and rendering. */
    public static final double CELL_PIXELS = 4.0;

    /** The block's grid: four 4-pixel cells along each axis, starting at pixels 0, 4, 8, and 12. */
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
     * Whether a prospective Singles Stack could support an item at {@code index}. Since all of its
     * slots are still empty, only the bottom layer can be supported. It is grounded when there is
     * no Singles Stack below; otherwise its visual column must be occupied in {@code seamBelow}.
     * New blocks are unrotated, so {@code index} is already in the visual frame.
     *
     * @param index the slot index the item would occupy in the new block
     * @param seamBelow the top-layer occupancy of the Singles Stack below, indexed by visual
     *     column, or null when there is no Singles Stack below
     * @return true when an item placed at {@code index} in the empty block would be supported
     */
    public static boolean freshBlockSupports(int index, @Nullable boolean[] seamBelow) {
        return isGroundedIn(new boolean[SinglesStackBE.SLOTS], index, 0, seamBelow);
    }

    /**
     * Whether a cell has support. Cells above the bottom consult the cell beneath them in the same
     * storage column. The bottom layer consults {@code seamBelow}, the top-layer occupancy of the
     * Singles Stack underneath. A null seam means there is no Singles Stack below, so the bottom
     * layer is grounded.
     *
     * @param index the slot index of the cell
     * @param handler the block's live slots, read for the cell below {@code index}
     * @param blockRotation the block's layout rotation in counterclockwise quarter turns
     * @param seamBelow the top-layer occupancy of the Singles Stack below, indexed by visual
     *     column, or null when there is no Singles Stack below
     * @return true when the cell at {@code index} is supported
     */
    public static boolean isGrounded(
            int index, SlotAccess handler, int blockRotation, @Nullable boolean[] seamBelow) {
        int[] xyz = GRID.xyzFromIndex(index);
        int y = xyz[1];

        if (y == 0) return seamBelow == null || seamSupports(index, blockRotation, seamBelow);

        int belowIndex = indexFromColumn(columnFromIndex(index), y - 1);

        return !handler.getStackInSlot(belowIndex).isEmpty();
    }

    /**
     * Applies {@link #isGrounded} to an occupancy snapshot rather than live slots. Column insertion
     * uses this to validate a proposed placement without mutating inventory.
     *
     * @param occupancy which of the block's slots hold items, indexed by slot
     * @param index the slot index of the cell
     * @param blockRotation the block's layout rotation in counterclockwise quarter turns
     * @param seamBelow the top-layer occupancy of the Singles Stack below, indexed by visual
     *     column, or null when there is no Singles Stack below
     * @return true when the cell at {@code index} is supported in {@code occupancy}
     */
    public static boolean isGroundedIn(
            boolean[] occupancy, int index, int blockRotation, @Nullable boolean[] seamBelow) {
        int y = GRID.xyzFromIndex(index)[1];

        if (y == 0) return seamBelow == null || seamSupports(index, blockRotation, seamBelow);

        return occupancy[indexFromColumn(columnFromIndex(index), y - 1)];
    }

    /**
     * Whether the top layer beneath a block occupies the visual column containing {@code index}.
     *
     * @param index the slot index of a bottom-layer cell
     * @param blockRotation the block's layout rotation in counterclockwise quarter turns
     * @param seamBelow the top-layer occupancy of the Singles Stack below, indexed by visual
     *     column; null supports nothing
     * @return true when that visual column is occupied in {@code seamBelow}
     */
    public static boolean seamSupports(
            int index, int blockRotation, @Nullable boolean[] seamBelow) {
        if (seamBelow == null) {
            return false;
        }
        return seamBelow[visualColumnFromStorage(columnFromIndex(index), blockRotation)];
    }

    /**
     * Returns the block-local collision shape of one stored cell.
     *
     * @param storageIndex the cell's slot index in storage order
     * @param blockRotation the block's layout rotation in counterclockwise quarter turns
     * @return the cached shape, in block coordinates from 0 to 1
     */
    public static VoxelShape shapeFor(int storageIndex, int blockRotation) {
        return GRID.localShape(storageIndex, blockRotation);
    }

    /**
     * The storage column a visual column occupies under a block rotation, the inverse of {@link
     * #visualColumnFromStorage}. The four rotations form a cycle, so the inverse of {@code r} is
     * its normalized inverse.
     *
     * @param visualColumn the visual column, z * {@link #GRID_EDGE} + x in the rotated frame
     * @param blockRotation the block's layout rotation in counterclockwise quarter turns
     * @return the storage column, z * {@link #GRID_EDGE} + x in the storage frame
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
     * Returns top-layer occupancy in visual columns, the coordinate system shared across a block
     * boundary even when adjacent blocks have different rotations.
     *
     * @param handler the block's slots
     * @param blockRotation the block's layout rotation in counterclockwise quarter turns
     * @return a new array, indexed by visual column, true where the top-layer cell is nonempty
     */
    public static boolean[] topLayerOccupancy(SlotAccess handler, int blockRotation) {
        boolean[] occupancy = new boolean[LAYER_SIZE];
        for (int column = 0; column < LAYER_SIZE; column++) {
            if (!handler.getStackInSlot(indexFromColumn(column, TOP_LAYER_Y)).isEmpty()) {
                occupancy[visualColumnFromStorage(column, blockRotation)] = true;
            }
        }
        return occupancy;
    }

    /**
     * The visual column a storage column occupies under a block rotation. Rotation permutes x and z
     * but never y, so columns always map to columns and only their horizontal identity moves.
     *
     * @param storageColumn the storage column, z * {@link #GRID_EDGE} + x in the storage frame
     * @param blockRotation the block's layout rotation in counterclockwise quarter turns
     * @return the visual column, z * {@link #GRID_EDGE} + x in the rotated frame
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
     * @param index the slot index
     * @return the storage column, from 0 to {@link #LAYER_SIZE} - 1
     */
    public static int columnFromIndex(int index) {
        return index % LAYER_SIZE;
    }

    /**
     * The slot holding the cell at {@code y} in a storage column.
     *
     * @param storageColumn the storage column, from 0 to {@link #LAYER_SIZE} - 1
     * @param y the layer index, 0 at the bottom
     * @return the slot index
     */
    public static int indexFromColumn(int storageColumn, int y) {
        return y * LAYER_SIZE + storageColumn;
    }

    /**
     * Returns a snapshot of which slots in a block contain items.
     *
     * @param handler the block's slots
     * @return a new array, indexed by slot, true where the slot is nonempty
     */
    public static boolean[] occupancyOf(SlotAccess handler) {
        boolean[] occupancy = new boolean[SinglesStackBE.SLOTS];
        for (int i = 0; i < SinglesStackBE.SLOTS; i++) {
            occupancy[i] = !handler.getStackInSlot(i).isEmpty();
        }
        return occupancy;
    }
}
