package com.github.crittscott.somestacks.util;

import com.github.crittscott.somestacks.block.BarStackBE;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.function.IntPredicate;
import java.util.stream.IntStream;

import javax.annotation.Nullable;

/**
 * Geometry and slot indexing shared by Bar Stack rendering, collision, ray targeting, and support.
 *
 * <p>A block contains eight layers of eight bars. Even layers run east-west, two bars across and
 * four deep; odd layers run north-south, four across and two deep. Slots are indexed from the
 * bottom layer upward and row by row within each layer.
 *
 * <p>A bar is supported when its footprint overlaps a bar in the layer below. This makes support
 * cross between the alternating orientations instead of following fixed columns. At a block
 * boundary, callers supply the lower block's top-layer occupancy as the supporting seam.
 *
 * <p>Bars do not rotate with the block; their orientation belongs to the layer.
 */
public final class BarCubeIdx {
    private BarCubeIdx() {}

    // Bar geometry is expressed in model pixels (1/16 of a block).
    private static final double BAR_HEIGHT = 2.0;

    /** X origins in even layers, where the bars' long axes run east-west. */
    private static final double[] EW_STARTS_X = {1.0, 9.0};

    /** Z origins in even layers. */
    private static final double[] EW_STARTS_Z = {0.5, 4.5, 8.5, 12.5};

    /** X span in even layers. */
    private static final double EW_WIDTH = 6.0;

    /** Z span in even layers. */
    private static final double EW_DEPTH = 3.0;

    /** X origins in odd layers, where the bars' long axes run north-south. */
    private static final double[] NS_STARTS_X = {0.5, 4.5, 8.5, 12.5};

    /** Z origins in odd layers. */
    private static final double[] NS_STARTS_Z = {1.0, 9.0};

    /** X span in odd layers. */
    private static final double NS_WIDTH = 3.0;

    /** Z span in odd layers. */
    private static final double NS_DEPTH = 6.0;

    /** Y origin of each layer. */
    private static final double[] STARTS_Y = {0, 2, 4, 6, 8, 10, 12, 14};

    /** Slots per layer; the two orientations arrange the same count differently. */
    public static final int LAYER_SIZE = EW_STARTS_X.length * EW_STARTS_Z.length;

    /** Layers per block. */
    private static final int LAYERS = STARTS_Y.length;

    private static final int TOP_LAYER_Y = LAYERS - 1;

    /** First local slot in the top layer, shared by live and staged seam occupancy. */
    public static final int TOP_LAYER_START = TOP_LAYER_Y * LAYER_SIZE;

    /** Slots in one block, and therefore slots in one {@link BarStackBE}. */
    public static final int CELLS = LAYER_SIZE * LAYERS;

    private static final AABB[] LOCAL_BOXES = new AABB[CELLS];
    private static final VoxelShape[] LOCAL_SHAPES = new VoxelShape[CELLS];

    static {
        for (int index = 0; index < CELLS; index++) {
            int[] xyz = xyzFromIndex(index);
            double minX = startPixelX(xyz[0], xyz[1]);
            double minY = startPixelY(xyz[1]);
            double minZ = startPixelZ(xyz[2], xyz[1]);
            double maxX = minX + barWidth(xyz[1]);
            double maxY = minY + barHeight(xyz[1]);
            double maxZ = minZ + barDepth(xyz[1]);
            LOCAL_SHAPES[index] = Block.box(minX, minY, minZ, maxX, maxY, maxZ);
            LOCAL_BOXES[index] = LOCAL_SHAPES[index].bounds();
        }
    }

    /**
     * For each position, the positions in the layer beneath whose footprints overlap it. For the
     * bottom layer these are top-layer positions of the Bar Stack below.
     */
    private static final int[][] SUPPORTERS = new int[CELLS][];

    static {
        for (int index = 0; index < CELLS; index++) {
            int[] xyz = xyzFromIndex(index);
            AABB footprint = getBarFootprint(xyz[0], xyz[1], xyz[2]);
            int belowStart = (xyz[1] == 0 ? TOP_LAYER_Y : xyz[1] - 1) * LAYER_SIZE;
            SUPPORTERS[index] =
                    IntStream.range(belowStart, belowStart + LAYER_SIZE)
                            .filter(below -> {
                                int[] belowXYZ = xyzFromIndex(below);
                                return footprint.intersects(
                                        getBarFootprint(belowXYZ[0], belowXYZ[1], belowXYZ[2]));
                            })
                            .toArray();
        }
    }

    /**
     * The block-local positions whose bars can hold up {@code index}: overlapping positions in the
     * layer beneath, which for the bottom layer is the top layer of the Bar Stack below.
     *
     * @param index the block-local slot index, from 0 to {@link #CELLS} - 1
     * @return the block-local slot indexes of the supporting positions; for a bottom-layer {@code
     *     index} these are top-layer indexes of the block below. The shared array must not be
     *     modified.
     */
    public static int[] supportersOf(int index) {
        return SUPPORTERS[index];
    }

    /**
     * Whether a prospective Bar Stack could support a bar at {@code index}. Since all of its slots
     * are still empty, only the bottom layer can be supported. It is grounded when there is no Bar
     * Stack below; otherwise its footprint must overlap {@code seamBelow}.
     *
     * @param index the block-local slot index of the prospective bar
     * @param seamBelow the top-layer occupancy of the Bar Stack below, indexed within the layer, or
     *     null when there is no Bar Stack below
     * @return true if a bar at {@code index} would be supported in the new block
     */
    public static boolean freshBlockSupports(int index, @Nullable boolean[] seamBelow) {
        return isGrounded(index, slot -> false, seamBelow);
    }

    /**
     * A bar's horizontal footprint in model pixels. Every footprint spans the same Y range, so
     * intersecting two compares X and Z only.
     */
    private static AABB getBarFootprint(int x, int y, int z) {
        double minX = startPixelX(x, y);
        double minZ = startPixelZ(z, y);
        double maxX = minX + barWidth(y);
        double maxZ = minZ + barDepth(y);
        return new AABB(minX, 0, minZ, maxX, 1, maxZ);
    }

    /**
     * Whether a bar has support. Layers above the bottom consult the layer beneath them in the same
     * block. The bottom layer consults {@code seamBelow}, the top-layer occupancy of the Bar Stack
     * underneath. A null seam means there is no Bar Stack below, so the bottom layer is grounded.
     *
     * @param index the block-local slot index of the bar
     * @param handler the block's slots, read for the occupancy of the layers above the bottom
     * @param seamBelow the top-layer occupancy of the Bar Stack below, indexed within the layer, or
     *     null when there is no Bar Stack below
     * @return true if the bar at {@code index} has support
     */
    public static boolean isGrounded(int index, SlotAccess handler, @Nullable boolean[] seamBelow) {
        return isGrounded(index, slot -> !handler.getStackInSlot(slot).isEmpty(), seamBelow);
    }

    /**
     * Evaluates live or proposed local occupancy using the same seam rule.
     *
     * @param index the block-local slot index of the bar
     * @param occupied tests whether a block-local slot holds a bar
     * @param seamBelow the top-layer occupancy of the Bar Stack below, indexed within the layer, or
     *     null when there is no Bar Stack below
     * @return true if the bar at {@code index} has support
     */
    public static boolean isGrounded(
            int index, IntPredicate occupied, @Nullable boolean[] seamBelow) {
        return isSupported(index, occupied, seamBelow == null ? null : slot -> seamBelow[slot]);
    }

    /**
     * Footprint support from local slots and the lower block's top layer.
     *
     * @param index the block-local slot index of the bar
     * @param occupied tests whether a block-local slot holds a bar
     * @param seamBelow tests whether a within-layer position of the lower block's top layer holds a
     *     bar, or null when there is no Bar Stack below, which grounds the bottom layer
     * @return true if an overlapping position beneath {@code index} is occupied, or if {@code
     *     index} is in the bottom layer and {@code seamBelow} is null
     */
    // A bottom index returns before the loop when seamBelow is null, so the loop tests seamBelow
    // only for a bottom index with a seam.
    @SuppressWarnings("NullAway")
    public static boolean isSupported(
            int index, IntPredicate occupied, @Nullable IntPredicate seamBelow) {
        boolean bottom = index < LAYER_SIZE;
        if (bottom && seamBelow == null) return true;
        for (int supporter : SUPPORTERS[index]) {
            if (bottom ? seamBelow.test(supporter - TOP_LAYER_START) : occupied.test(supporter))
                return true;
        }
        return false;
    }

    /**
     * Whether the top layer beneath a block overlaps the footprint of {@code index}. Layer 7 runs
     * north-south and layer 0 east-west, so the alternating pattern continues across a block
     * boundary and uses the same footprint test as support within a block.
     *
     * @param index a block-local slot index; only its position within its layer is used, tested as
     *     a bottom-layer position
     * @param seamBelow the top-layer occupancy of the block below, indexed within the layer, or
     *     null
     * @return true if an overlapping seam position is occupied; false when {@code seamBelow} is
     *     null
     */
    public static boolean seamSupports(int index, boolean[] seamBelow) {
        if (seamBelow == null) {
            return false;
        }
        return isSupported(index % LAYER_SIZE, slot -> false, slot -> seamBelow[slot]);
    }

    /**
     * Returns the block-local collision shape of one bar slot.
     *
     * @param index the block-local slot index
     * @return the cached shape of the bar at {@code index}
     */
    public static VoxelShape shapeFor(int index) {
        return LOCAL_SHAPES[index];
    }

    /**
     * Returns the cached block-local bounds used by collision, targeting, and rendering.
     *
     * @param index the block-local slot index
     * @return the bar's bounds in block units, relative to the block's minimum corner
     */
    public static AABB localBox(int index) {
        return LOCAL_BOXES[index];
    }

    /**
     * Converts a slot index to its within-layer X and Z indexes and its bottom-based layer index.
     *
     * @param idx the block-local slot index
     * @return a new array {x, y, z}: the within-layer X index, the layer index, and the
     *     within-layer Z index
     */
    public static int[] xyzFromIndex(int idx) {
        int y = idx / LAYER_SIZE;
        int withinLayer = idx % LAYER_SIZE;

        // A layer is indexed row by row, so its own count of bars along X divides the index.
        int barsAlongX = isEWLayer(y) ? EW_STARTS_X.length : NS_STARTS_X.length;
        int z = withinLayer / barsAlongX;
        int x = withinLayer % barsAlongX;
        return new int[] {x, y, z};
    }

    /**
     * Returns the bar's Z span in model pixels for layer {@code y}.
     *
     * @param y the layer index, counted from the bottom
     * @return the Z span in model pixels
     */
    public static double barDepth(int y) {
        return isEWLayer(y) ? EW_DEPTH : NS_DEPTH;
    }

    /**
     * Returns a bar's constant Y span in model pixels; {@code y} keeps all span helpers
     * layer-indexed.
     *
     * @param y the layer index, counted from the bottom; it does not affect the result
     * @return the Y span in model pixels
     */
    public static double barHeight(int y) {
        return BAR_HEIGHT;
    }

    /**
     * Returns the bar's X span in model pixels for layer {@code y}.
     *
     * @param y the layer index, counted from the bottom
     * @return the X span in model pixels
     */
    public static double barWidth(int y) {
        return isEWLayer(y) ? EW_WIDTH : NS_WIDTH;
    }

    /**
     * Returns an empty seam used to continue a support cascade after a Bar Stack is removed.
     *
     * @return a new all-false top-layer occupancy array of {@link #LAYER_SIZE} entries
     */
    public static boolean[] emptySeam() {
        return new boolean[LAYER_SIZE];
    }

    /**
     * Whether layer {@code y} lays its bars east-west, along X; the other layers lay them
     * north-south, along Z.
     *
     * @param y the layer index, counted from the bottom
     * @return true for an east-west layer, which is every even layer
     */
    public static boolean isEWLayer(int y) {
        return y % 2 == 0;
    }

    /**
     * Returns a snapshot of which slots in a block contain bars.
     *
     * @param handler the Bar Stack's slots
     * @return a new array indexed by block-local slot, true where the slot is not empty
     */
    public static boolean[] occupancyOf(SlotAccess handler) {
        boolean[] occupancy = new boolean[BarStackBE.SLOTS];
        for (int i = 0; i < BarStackBE.SLOTS; i++) {
            occupancy[i] = !handler.getStackInSlot(i).isEmpty();
        }
        return occupancy;
    }

    /**
     * Returns a bar's X origin in model pixels from its within-layer X index and layer.
     *
     * @param x the within-layer X index
     * @param y the layer index, counted from the bottom
     * @return the bar's minimum X in model pixels
     */
    public static double startPixelX(int x, int y) {
        return isEWLayer(y) ? EW_STARTS_X[x] : NS_STARTS_X[x];
    }

    /**
     * Returns a layer's Y origin in model pixels.
     *
     * @param y the layer index, counted from the bottom
     * @return the layer's minimum Y in model pixels
     */
    public static double startPixelY(int y) {
        return STARTS_Y[y];
    }

    /**
     * Returns a bar's Z origin in model pixels from its within-layer Z index and layer.
     *
     * @param z the within-layer Z index
     * @param y the layer index, counted from the bottom
     * @return the bar's minimum Z in model pixels
     */
    public static double startPixelZ(int z, int y) {
        return isEWLayer(y) ? EW_STARTS_Z[z] : NS_STARTS_Z[z];
    }

    /**
     * Returns the top layer's occupancy, which is the supporting seam for the Bar Stack above. The
     * snapshot lets a support cascade retain the seam after its source block has been emptied and
     * removed from the world.
     *
     * @param handler the Bar Stack's slots
     * @return a new array of {@link #LAYER_SIZE} entries indexed within the top layer, true where
     *     the slot is not empty
     */
    public static boolean[] topLayerOccupancy(SlotAccess handler) {
        boolean[] occupancy = new boolean[LAYER_SIZE];
        for (int i = 0; i < LAYER_SIZE; i++) {
            occupancy[i] = !handler.getStackInSlot(TOP_LAYER_START + i).isEmpty();
        }
        return occupancy;
    }
}
