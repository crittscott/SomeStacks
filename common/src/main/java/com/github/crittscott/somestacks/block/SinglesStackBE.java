package com.github.crittscott.somestacks.block;

import com.github.crittscott.somestacks.CommonRegistry;
import com.github.crittscott.somestacks.server.WorldEdits;
import com.github.crittscott.somestacks.util.ItemOps;
import com.github.crittscott.somestacks.util.QuarterTurns;
import com.github.crittscott.somestacks.util.SinglesCubeIdx;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;

import javax.annotation.Nullable;

/**
 * One Singles Stack: 64 single items drawn as a rotatable 4 x 4 x 4 grid.
 *
 * <p>A slot index is a cell, not a place in a bag, and every item must sit on one directly below it
 * or on the seam with the Singles Stack beneath. A vertical run of these is a {@link
 * SinglesColumn}, which is what automation addresses; this class owns one block's cells, its shape,
 * its layout rotation, and a rotation for each rendered item.
 *
 * <p>Automation exposure is loader-specific and lives outside this class; those views adapt this
 * block's whole column through {@link #itemRun()}, and {@link #getItems()} is only this block's
 * local storage.
 */
public class SinglesStackBE extends StackBlockEntity {
    /** Cells in one block. The column's flat range is this times its height. */
    public static final int SLOTS = SinglesCubeIdx.CELLS;

    /**
     * The saved-data key for the per-cell item rotations: an int array of {@link #SLOTS} quarter
     * turns.
     */
    public static final String TAG_CUBE_ROTATIONS = "CubeRotations";

    private int[] cubeRotations = new int[SLOTS];

    /**
     * Creates the block entity for a Singles Stack block, with every cell empty and unrotated.
     *
     * @param pos the block's position
     * @param state the block's state, whose horizontal facing is the layout rotation
     */
    public SinglesStackBE(BlockPos pos, BlockState state) {
        super(CommonRegistry.singlesStackBe(), pos, state, SLOTS);
    }

    @Override
    public boolean admits(ItemStack stack) {
        return isValidSinglesItem(stack);
    }

    /** Takes the one item only when the hand can hold it; see {@link #extractAt}. */
    @Override
    public ItemStack extractIntoHand(int index, ItemStack hand, ServerPlayer player) {
        return ItemOps.canTakeIntoHand(hand, items.getStackInSlot(index))
                ? extractAt(index, player)
                : ItemStack.EMPTY;
    }

    @Override
    public int slotLimit() {
        return 1;
    }

    /**
     * The column this block belongs to, or null on the client.
     *
     * <p>Resolved once a tick and held, because a machine reading this block's automation view
     * resolves the column once per slot it walks. See {@link StorageStackBE#pile()} for the full
     * reasoning.
     *
     * @return the resolved column holding this block, or null on the client
     */
    @Nullable
    public SinglesColumn column() {
        return (SinglesColumn) itemRun();
    }

    @Override
    protected StackRunItemAccess resolveRun(ServerLevel serverLevel) {
        return SinglesColumn.resolve(serverLevel, getBlockPos());
    }

    /**
     * Whether Singles accepts this item. Items from disabled namespaces and items accepted by Bar
     * are excluded, so widening the reloadable {@code somestacks:ingots} item tag narrows what
     * Singles accepts.
     *
     * @param stack the stack to test; an empty stack is never valid
     * @return whether a Singles Stack may store the item
     */
    public static boolean isValidSinglesItem(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        if (ItemOps.isItemFromDisabledMod(stack)) {
            return false;
        }
        return !BarStackBE.isValidBarItem(stack);
    }

    @Override
    protected AABB cellBox(int slot) {
        return SinglesCubeIdx.GRID.localBox(slot, getRotation());
    }

    /**
     * The layout rotation of the cell grid, read from the block state's horizontal facing.
     *
     * @return the rotation in quarter turns, 0 to 3
     */
    public int getRotation() {
        return blockRotation();
    }

    /**
     * Changes the native facing on a server level; the cached shape follows the new rotation.
     *
     * @param rotation the new layout rotation in quarter turns
     */
    public void setRotation(int rotation) {
        if (level instanceof ServerLevel) {
            level.setBlock(
                    getBlockPos(),
                    getBlockState()
                            .setValue(
                                    StackBlock.HORIZONTAL_FACING,
                                    QuarterTurns.toDirection(rotation)),
                    Block.UPDATE_ALL);
        }
    }

    /**
     * The rendered rotation of the item at {@code index}, which must be in {@code [0, SLOTS)}.
     *
     * @param index the cell whose item rotation is read
     * @return the item's rotation in quarter turns, 0 to 3
     */
    public int getCubeRotation(int index) {
        return cubeRotations[index];
    }

    /**
     * Sets the rendered item rotation at {@code index} modulo four and publishes immediately unless
     * a batch is open. The index must be in {@code [0, SLOTS)}.
     *
     * @param index the cell whose item rotation is set
     * @param cubeRot the item's rotation in quarter turns; any value, taken modulo four
     */
    public void setCubeRotation(int index, int cubeRot) {
        cubeRotations[index] = QuarterTurns.normalize(cubeRot);
        markDataChanged();
        if (!isBatching()) {
            syncToClients();
        }
    }

    /**
     * Takes the item out of the named cell and settles the visual column above it downward, drawing
     * items across block seams as needed so nothing is left unsupported.
     *
     * @param index the occupied cell to empty, in {@code [0, SLOTS)}
     * @param actor the player structural cleanup is attributed to, or null for automation
     * @return the extracted item
     */
    // Extraction runs on the server against a placed stack, whose level is its live ServerLevel.
    @SuppressWarnings("NullAway")
    public ItemStack extractAt(int index, @Nullable ServerPlayer actor) {
        ServerLevel serverLevel = (ServerLevel) level;
        int column = SinglesCubeIdx.columnFromIndex(index);
        int y = SinglesCubeIdx.GRID.xyzFromIndex(index)[1];

        ItemStack extracted;
        beginBatch();
        try {
            extracted = items.extractItem(index, 1);
            shiftColumnDown(column, y);
        } finally {
            endBatchWithoutPublish();
        }

        drawDownColumn(serverLevel, column, actor);
        return extracted;
    }

    /**
     * Whether the index names an empty cell supported in its visual column, including across the
     * rotation-aware seam with the Singles block below.
     *
     * @param index the cell to test, in {@code [0, SLOTS)}
     * @return whether the cell is empty and supported
     */
    // Deposit checks and extraction query a placed stack, whose level is set.
    @SuppressWarnings("NullAway")
    @Override
    public boolean canDepositAt(int index) {
        return super.canDepositAt(index)
                && SinglesCubeIdx.isGrounded(
                        index, items, getRotation(), supportSeamBeneath(level, getBlockPos()));
    }

    /**
     * The visual-column occupancy supporting the bottom layer at {@code pos}.
     *
     * @param level the level holding the block
     * @param pos the position of the Singles Stack whose bottom layer is supported
     * @return the top-layer occupancy of the Singles Stack below, by visual column, or null when
     *     the block below is not a Singles Stack
     */
    @Nullable
    public static boolean[] supportSeamBeneath(Level level, BlockPos pos) {
        if (level.getBlockEntity(pos.below()) instanceof SinglesStackBE below) {
            return SinglesCubeIdx.topLayerOccupancy(below.items, below.getRotation());
        }
        return null;
    }

    /**
     * Closes the gap one column left behind: every occupied cell above {@code fromY} moves down
     * exactly one layer, carrying its rotation. The shift is positional rather than a compaction,
     * so gaps that automation inserts created are preserved rather than quietly closed, and it
     * always leaves the top cell of the column empty for the block above to hand down into.
     *
     * <p>The cell moved into is always empty — vacated by the extraction that started the pass,
     * emptied by the previous step, or empty already — so the item is written straight into it
     * rather than inserted. Validity gates what a deposit may add rather than what the structure
     * may carry, so an item stored before a data pack reload narrowed the rule still moves with its
     * column.
     */
    private void shiftColumnDown(int column, int fromY) {
        for (int checkY = fromY + 1; checkY < SinglesCubeIdx.LAYERS; checkY++) {
            int sourceIndex = SinglesCubeIdx.indexFromColumn(column, checkY);

            if (!items.getStackInSlot(sourceIndex).isEmpty()) {
                int targetIndex = SinglesCubeIdx.indexFromColumn(column, checkY - 1);

                items.setStackInSlot(targetIndex, items.extractItem(sourceIndex, 1));

                cubeRotations[targetIndex] = cubeRotations[sourceIndex];
            }
        }
    }

    /**
     * Draws a column down through the Singles Stacks above, so a vertical run behaves as one stack.
     * Each shift vacates the top cell of its column, so exactly one item crosses each block
     * boundary and the receiving cell is always free. The column is matched between blocks through
     * visual coordinates, because two stacked blocks may carry different rotations and the run the
     * player sees as continuous is the visual one. The walk ends at the first block that hands
     * nothing down. The receiving cell is written directly, for the reason {@link #shiftColumnDown}
     * gives.
     */
    private void drawDownColumn(ServerLevel columnLevel, int column, @Nullable ServerPlayer actor) {
        SinglesStackBE be = this;
        int col = column;

        while (true) {
            SinglesStackBE next = null;
            int nextColumn = -1;

            if (columnLevel.getBlockEntity(be.getBlockPos().above())
                    instanceof SinglesStackBE above) {
                int visualColumn = SinglesCubeIdx.visualColumnFromStorage(col, be.getRotation());
                int aboveColumn =
                        SinglesCubeIdx.storageColumnFromVisual(visualColumn, above.getRotation());

                int sourceIndex = SinglesCubeIdx.indexFromColumn(aboveColumn, 0);

                if (!above.items.getStackInSlot(sourceIndex).isEmpty()) {
                    int targetIndex =
                            SinglesCubeIdx.indexFromColumn(col, SinglesCubeIdx.TOP_LAYER_Y);

                    be.beginBatch();
                    above.beginBatch();
                    try {
                        be.items.setStackInSlot(
                                targetIndex, above.items.extractItem(sourceIndex, 1));
                        // Block rotation turns a cell's position but never the item in it, so the
                        // stored rotation carries an item's facing across a change of frame as is.
                        be.cubeRotations[targetIndex] = above.cubeRotations[sourceIndex];
                        above.shiftColumnDown(aboveColumn, 0);
                    } finally {
                        above.endBatchWithoutPublish();
                        be.endBatchWithoutPublish();
                    }

                    next = above;
                    nextColumn = aboveColumn;
                }
            }

            be.publishColumnEdit(columnLevel, actor);

            if (next == null) {
                return;
            }

            be = next;
            col = nextColumn;
        }
    }

    /**
     * Publishes one block's settled contents. An emptied block removes itself, except while another
     * Singles Stack sits directly above it: severing a column there would strand the run above with
     * nothing to fall onto. Removing a block therefore clears any empty blocks it was covering.
     *
     * <p>A block protection refuses to remove stays, and publishes as the empty block it now is.
     */
    private void publishColumnEdit(ServerLevel columnLevel, @Nullable ServerPlayer actor) {
        clearEmptyCubeRotations();

        if (isEmpty()
                && !(columnLevel.getBlockEntity(getBlockPos().above()) instanceof SinglesStackBE)
                && WorldEdits.removeChecked(actor, columnLevel, getBlockPos())) {
            removeEmptyBelow(columnLevel, getBlockPos().below(), actor);
            return;
        }

        markDataChanged();
        schedulePublish();
    }

    /** Stops at the first block that is not an empty Singles Stack, or that protection keeps. */
    private static void removeEmptyBelow(
            ServerLevel columnLevel, BlockPos pos, @Nullable ServerPlayer actor) {
        BlockPos current = pos;

        while (columnLevel.getBlockEntity(current) instanceof SinglesStackBE be && be.isEmpty()) {
            if (!WorldEdits.removeChecked(actor, columnLevel, current)) {
                return;
            }
            current = current.below();
        }
    }

    /**
     * An empty cell carries no orientation, so the next item deposited into it cannot inherit the
     * previous occupant's rotation.
     */
    private void clearEmptyCubeRotations() {
        for (int i = 0; i < cubeRotations.length; i++) {
            if (items.getStackInSlot(i).isEmpty()) {
                cubeRotations[i] = 0;
            }
        }
    }

    @Override
    protected boolean isValidClientStackData(CompoundTag tag) {
        int[] rotations = tag.getIntArray(TAG_CUBE_ROTATIONS).orElse(null);
        if (rotations == null || rotations.length != SLOTS) return false;
        for (int rotation : rotations) {
            if (rotation < 0 || rotation >= QuarterTurns.COUNT) return false;
        }
        return true;
    }

    @Override
    protected void loadStackData(ValueInput input) {
        int[] loaded = input.getIntArray(TAG_CUBE_ROTATIONS).orElse(null);
        if (loaded != null && loaded.length == SLOTS) {
            cubeRotations = loaded.clone();
            for (int i = 0; i < cubeRotations.length; i++) {
                cubeRotations[i] = QuarterTurns.normalize(cubeRotations[i]);
            }
        } else {
            cubeRotations = new int[SLOTS];
        }
    }

    @Override
    protected void saveStackData(ValueOutput output) {
        // IntArrayTag holds the array it is given, and an integrated server hands its update
        // packets to the client unserialized: both sides must get their own copy, or the client
        // renders the server's in-progress rotations against its own not-yet-updated items.
        output.putIntArray(TAG_CUBE_ROTATIONS, cubeRotations.clone());
    }
}
