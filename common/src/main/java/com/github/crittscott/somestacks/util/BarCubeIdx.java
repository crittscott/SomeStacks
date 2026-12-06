package com.github.crittscott.somestacks.util;

import com.github.crittscott.somestacks.block.BarStackBE;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Arrays;
import java.util.function.IntPredicate;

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
    private static final int TOP_LAYER_START = TOP_LAYER_Y * LAYER_SIZE;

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
            LOCAL_SHAPES[index] =
                    Block.box(
                            minX,
                            minY,
                            minZ,
                            minX + barWidth(xyz[1]),
                            minY + barHeight(xyz[1]),
                            minZ + barDepth(xyz[1]));
            LOCAL_BOXES[index] = LOCAL_SHAPES[index].bounds();
        }
    }

    private static final int[][] SUPPORTING_SLOTS = buildSupportingSlots();

    private static int[][] buildSupportingSlots() {
        int[][] supports = new int[CELLS][];
        for (int index = 0; index < CELLS; index++) {
            int[] xyz = xyzFromIndex(index);
            int belowLayer = xyz[1] == 0 ? TOP_LAYER_Y : xyz[1] - 1;
            AABB footprint = getBarFootprint(xyz[0], xyz[1], xyz[2]);
            int[] candidates = new int[LAYER_SIZE];
            int count = 0;
            for (int i = 0; i < LAYER_SIZE; i++) {
                int belowIndex = belowLayer * LAYER_SIZE + i;
                int[] below = xyzFromIndex(belowIndex);
                if (footprint.intersects(getBarFootprint(below[0], below[1], below[2]))) {
                    candidates[count++] = belowIndex;
                }
            }
            supports[index] = Arrays.copyOf(candidates, count);
        }
        return supports;
    }

    /**
     * Cached block-local bounds shared by rendering, targeting, and collision.
     *
     * @param index the slot index, 0 to {@link #CELLS} - 1
     * @return the slot's bar bounds in block units (0 to 1)
     */
    public static AABB localBox(int index) {
        return LOCAL_BOXES[index];
    }

    /**
     * A bar's horizontal footprint in model pixels. Every footprint spans the same Y range, so
     * {@link AABB#intersects(AABB)} between two of them compares X and Z only.
     */
    private static AABB getBarFootprint(int x, int y, int z) {
        double minX = startPixelX(x, y);
        double minZ = startPixelZ(z, y);
        double maxX = minX + barWidth(y);
        double maxZ = minZ + barDepth(y);
        return new AABB(minX, 0, minZ, maxX, 1, maxZ);
    }

    /**
     * Whether a bar at {@code index} has support, the one Bar support rule. A bar above the bottom
     * layer needs an overlapping bar in the layer beneath it, read through {@code occupied}. A
     * bottom-layer bar needs an overlapping bar in {@code seamBelow}, the top-layer occupancy of
     * the Bar Stack underneath, or stands on the world when that is null.
     *
     * @param index the slot index of the bar, 0 to {@link #CELLS} - 1
     * @param occupied whether a slot index in this block holds a bar
     * @param seamBelow the top-layer occupancy of the Bar Stack below, {@link #LAYER_SIZE} long, or
     *     null when the block rests on something other than a Bar Stack
     * @return true when the bar at {@code index} is supported
     */
    public static boolean isGrounded(
            int index, IntPredicate occupied, @Nullable boolean[] seamBelow) {
        if (index < LAYER_SIZE) {
            return seamBelow == null || seamSupports(index, seamBelow);
        }
        for (int belowIndex : SUPPORTING_SLOTS[index]) {
            if (occupied.test(belowIndex)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Whether the top layer beneath a block overlaps bottom-layer slot {@code index}. Layer 7 runs
     * north-south and layer 0 east-west, so the alternating pattern continues across a block
     * boundary and uses the same footprint test as support within a block.
     *
     * @param index the bottom-layer slot index, 0 to {@link #LAYER_SIZE} - 1
     * @param seamBelow the top-layer occupancy of the Bar Stack below, {@link #LAYER_SIZE} long
     * @return true when an occupied top-layer slot below overlaps the slot's footprint
     */
    public static boolean seamSupports(int index, boolean[] seamBelow) {
        for (int belowIndex : SUPPORTING_SLOTS[index]) {
            if (seamBelow[belowIndex % LAYER_SIZE]) {
                return true;
            }
        }

        return false;
    }

    /**
     * Returns the block-local collision shape of one bar slot.
     *
     * @param index the slot index, 0 to {@link #CELLS} - 1
     * @return the cached shape of the slot's bar
     */
    public static VoxelShape shapeFor(int index) {
        return LOCAL_SHAPES[index];
    }

    /**
     * Converts a slot index to its within-layer X and Z indexes and its bottom-based layer index.
     *
     * @param idx the slot index, 0 to {@link #CELLS} - 1
     * @return a new array of {@code {x, y, z}}, where y is the layer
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
     * @param y the layer index, 0 at the bottom
     * @return the Z span in model pixels
     */
    public static double barDepth(int y) {
        return isEWLayer(y) ? EW_DEPTH : NS_DEPTH;
    }

    /**
     * Returns the bar's Y span in model pixels for layer {@code y}.
     *
     * @param y the layer index, 0 at the bottom
     * @return the Y span in model pixels, the same for every layer
     */
    public static double barHeight(int y) {
        return BAR_HEIGHT;
    }

    /**
     * Returns the bar's X span in model pixels for layer {@code y}.
     *
     * @param y the layer index, 0 at the bottom
     * @return the X span in model pixels
     */
    public static double barWidth(int y) {
        return isEWLayer(y) ? EW_WIDTH : NS_WIDTH;
    }

    /**
     * Returns an empty seam used to continue a support cascade after a Bar Stack is removed.
     *
     * @return a new all-false occupancy array, {@link #LAYER_SIZE} long
     */
    public static boolean[] emptySeam() {
        return new boolean[LAYER_SIZE];
    }

    /**
     * Whether layer {@code y} lays its bars' long axes east-west, along X.
     *
     * @param y the layer index, 0 at the bottom
     * @return true for even layers, false for odd ones
     */
    public static boolean isEWLayer(int y) {
        return y % 2 == 0;
    }

    /**
     * Returns a snapshot of which slots in a block contain bars.
     *
     * @param handler the Bar Stack's item storage
     * @return a new array indexed by slot, true where the slot is not empty
     */
    public static boolean[] occupancyOf(StackItemStorage handler) {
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
     * @param y the layer index, 0 at the bottom
     * @return the X origin in model pixels
     */
    public static double startPixelX(int x, int y) {
        return isEWLayer(y) ? EW_STARTS_X[x] : NS_STARTS_X[x];
    }

    /**
     * Returns a layer's Y origin in model pixels.
     *
     * @param y the layer index, 0 at the bottom
     * @return the Y origin in model pixels
     */
    public static double startPixelY(int y) {
        return STARTS_Y[y];
    }

    /**
     * Returns a bar's Z origin in model pixels from its within-layer Z index and layer.
     *
     * @param z the within-layer Z index
     * @param y the layer index, 0 at the bottom
     * @return the Z origin in model pixels
     */
    public static double startPixelZ(int z, int y) {
        return isEWLayer(y) ? EW_STARTS_Z[z] : NS_STARTS_Z[z];
    }

    /**
     * Returns the top layer's occupancy, which is the supporting seam for the Bar Stack above. The
     * snapshot lets a support cascade retain the seam after its source block has been emptied and
     * removed from the world.
     *
     * @param handler the Bar Stack's item storage
     * @return a new array, {@link #LAYER_SIZE} long, true where a top-layer slot is not empty
     */
    public static boolean[] topLayerOccupancy(StackItemStorage handler) {
        boolean[] occupancy = new boolean[LAYER_SIZE];
        for (int i = 0; i < LAYER_SIZE; i++) {
            occupancy[i] = !handler.getStackInSlot(TOP_LAYER_START + i).isEmpty();
        }
        return occupancy;
    }
}
