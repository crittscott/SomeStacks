package com.github.crittscott.somestacks.block;

import com.github.crittscott.somestacks.server.WorldEdits;
import com.github.crittscott.somestacks.util.BlockType;
import com.github.crittscott.somestacks.util.QuarterTurns;
import com.github.crittscott.somestacks.util.SinglesCubeIdx;
import com.github.crittscott.somestacks.util.ViewRay;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.List;
import java.util.function.IntFunction;
import java.util.function.IntPredicate;

import javax.annotation.Nullable;

/**
 * A maximal contiguous vertical run of Singles Stacks, addressed as one inventory by automation.
 *
 * <p>Cells are a structure, not a bag: a slot index is a position and every item must rest on the
 * cell beneath it or on the seam with the Singles Stack below. Insertion is the
 * one-item-per-position insertion of {@link StackRun#insertAt}, with that support rule.
 *
 * <p>Automation uses the same extraction behavior as the player: the target cell is emptied and its
 * visual column shifts down without drops or horizontal movement. Singles cannot use the Bar
 * column's topmost-item backfill because different items are not interchangeable.
 *
 * <p>An instance describes the run bounds at resolution time. Block entities cache it for the
 * current tick, and placement or removal invalidates every affected cache immediately.
 */
public final class SinglesColumn extends StackRun<SinglesStackBE> {
    private SinglesColumn(ServerLevel level, List<SinglesStackBE> blocks) {
        super(level, blocks, SinglesStackBE.SLOTS, BlockType.SINGLES_STACK);
    }

    /**
     * Walks the world for the run containing {@code pos}. Every caller reaches this through the
     * per-tick cache {@link StackBlockEntity#itemRun()} keeps; {@link StorageStackBE#pile()} says
     * why.
     */
    static SinglesColumn resolve(ServerLevel level, BlockPos pos) {
        return new SinglesColumn(level, resolveBlocks(level, pos, SinglesStackBE.class));
    }

    // Insertion

    /**
     * Whether a player may deposit into cell {@code slot} of the Singles Stack at {@code pos}, or
     * of a new one about to be placed there: the cell must be empty and supported in its visual
     * column, which for a bottom-layer cell means across the rotation-aware seam with the Singles
     * Stack below.
     *
     * @param level the level holding the block
     * @param pos the block's position
     * @param slot the local cell, in {@code [0, SinglesStackBE.SLOTS)}
     * @param occupied which local cells of the block hold an item
     * @param rotation the block's layout rotation in quarter turns
     * @return whether an item may be deposited at {@code slot}
     */
    static boolean canDepositAt(
            Level level, BlockPos pos, int slot, IntPredicate occupied, int rotation) {
        return !occupied.test(slot)
                && SinglesCubeIdx.isSupported(
                        slot, occupied, rotation, supportSeamBeneath(level, pos));
    }

    /**
     * The collision a new Singles Stack at {@code pos} would have once it holds a player's first
     * deposit along {@code ray}, or null when that deposit would find no supported cell. Changes
     * nothing. The cell is the one {@link StackBlockEntity#depositTarget} picks in an empty block,
     * accepted by the {@link #canDepositAt} rule a placed block applies.
     *
     * @param level the level the block would be placed in
     * @param pos the position of the new block
     * @param rotation the new block's layout rotation in quarter turns, from its placement state
     * @param ray the player's view ray, which picks the cell of the first deposit
     * @return the block-local shape after the first deposit, or null when no supported cell is
     *     targeted
     */
    @Nullable
    public static VoxelShape firstDepositShape(
            Level level, BlockPos pos, int rotation, ViewRay ray) {
        int slot =
                ray.lastEmptyBeforeOccupied(
                        SinglesStackBE.SLOTS,
                        null,
                        cell -> SinglesCubeIdx.GRID.worldBox(cell, rotation, pos));
        return slot >= 0 && canDepositAt(level, pos, slot, local -> false, rotation)
                ? SinglesCubeIdx.shapeFor(slot, rotation)
                : null;
    }

    /**
     * The live seam supporting the bottom layer at {@code pos}; see {@link SinglesCubeIdx#seamOf}.
     *
     * @param level the level holding the column
     * @param pos the position whose block below is examined
     * @return the below block's top-layer occupancy by visual column, or {@code null} when no
     *     Singles Stack is below
     */
    @Nullable
    static IntPredicate supportSeamBeneath(Level level, BlockPos pos) {
        if (level.getBlockEntity(pos.below()) instanceof SinglesStackBE below) {
            return SinglesCubeIdx.seamOf(
                    local -> !below.items.getStackInSlot(local).isEmpty(), below.getRotation());
        }
        return null;
    }

    /**
     * A cell is supported when the cell beneath it is occupied, which for a bottom layer means the
     * top-layer cell in the same visual column of the block below, and for the bottom block of all
     * means the world. A block growth would add has the layout {@link #headroomRotation} gives it.
     */
    @Override
    protected boolean isSupported(int blockIndex, int slot, IntFunction<ItemStack> contents) {
        int blockStart = blockIndex * SinglesStackBE.SLOTS;
        return SinglesCubeIdx.isSupported(
                slot,
                local -> !contents.apply(blockStart + local).isEmpty(),
                rotationOf(blockIndex),
                blockIndex == 0
                        ? null
                        : SinglesCubeIdx.seamOf(
                                local ->
                                        !contents.apply(blockStart - SinglesStackBE.SLOTS + local)
                                                .isEmpty(),
                                rotationOf(blockIndex - 1)));
    }

    @Override
    protected VoxelShape freshCellShape(int slot) {
        return SinglesCubeIdx.shapeFor(slot, headroomRotation());
    }

    /**
     * The layout rotation of the block growth would add above the run: the facing {@link
     * StackBlock#placementState} gives the block {@link StackRun#growBlock} places.
     */
    private int headroomRotation() {
        return QuarterTurns.fromDirection(
                StackBlock.placementState(
                                BlockType.SINGLES_STACK.getBlock(), level, topPos().above())
                        .getValue(StackBlock.HORIZONTAL_FACING));
    }

    /** The layout rotation of the block at {@code blockIndex}, or a headroom block's. */
    private int rotationOf(int blockIndex) {
        return blockIndex < blocks.size()
                ? blocks.get(blockIndex).getRotation()
                : headroomRotation();
    }

    // Extraction

    /**
     * Draws a column down through the Singles Stacks above {@code start}, so a vertical run behaves
     * as one stack; {@code start} has already shifted its own column down from the emptied cell.
     * Each shift vacates the top cell of its column, so exactly one item crosses each block
     * boundary and the receiving cell is always free. The column is matched between blocks through
     * visual coordinates, because two stacked blocks may carry different rotations and the run the
     * player sees as continuous is the visual one. The walk ends at the first block that hands
     * nothing down. The receiving cell is written directly, for the reason {@link
     * SinglesStackBE#shiftColumnDown} gives.
     *
     * @param columnLevel the server level holding the column
     * @param start the block whose column was just shifted
     * @param column the shifted storage column of {@code start}
     * @param actor the player responsible for cleanup, or null for automation
     */
    static void drawDownColumn(
            ServerLevel columnLevel,
            SinglesStackBE start,
            int column,
            @Nullable ServerPlayer actor) {
        SinglesStackBE be = start;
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
                        be.setCubeRotation(targetIndex, above.getCubeRotation(sourceIndex));
                        above.shiftColumnDown(aboveColumn, 0);
                    } finally {
                        above.endBatchWithoutPublish();
                        be.endBatchWithoutPublish();
                    }

                    next = above;
                    nextColumn = aboveColumn;
                }
            }

            publishColumnEdit(columnLevel, be, actor);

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
    private static void publishColumnEdit(
            ServerLevel columnLevel, SinglesStackBE be, @Nullable ServerPlayer actor) {
        be.clearEmptyCubeRotations();

        BlockPos pos = be.getBlockPos();
        if (be.isEmpty()
                && !(columnLevel.getBlockEntity(pos.above()) instanceof SinglesStackBE)
                && WorldEdits.removeChecked(actor, columnLevel, pos)) {
            removeEmptyBelow(columnLevel, pos.below(), actor);
            return;
        }

        be.markDataChanged();
        be.schedulePublish();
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
     * Takes the item at {@code flatSlot} through the block's own removal, so automation and the
     * player leave the column in the same state: the cells above the hole shift down one layer in
     * that column, drawing from the Singles Stacks above and removing any block the walk empties.
     *
     * @param flatSlot the position to extract, numbered from the bottom block upward
     * @param amount the requested maximum; any positive value can extract the position's one item
     * @param simulate whether to report the result without changing the column
     * @return the one item at {@code flatSlot}, or an empty stack when extraction is not possible
     */
    @Override
    public ItemStack extract(int flatSlot, int amount, boolean simulate) {
        if (flatSlot < 0 || flatSlot >= totalSlots() || amount < 1) {
            return ItemStack.EMPTY;
        }

        ItemStack inSlot = getSlot(flatSlot);
        if (inSlot.isEmpty()) {
            return ItemStack.EMPTY;
        }

        if (simulate) {
            return inSlot.copyWithCount(1);
        }

        return blockOf(flatSlot).extractAt(localSlot(flatSlot), null);
    }
}
