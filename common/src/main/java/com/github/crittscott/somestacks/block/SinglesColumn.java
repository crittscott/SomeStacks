package com.github.crittscott.somestacks.block;

import com.github.crittscott.somestacks.util.BlockType;
import com.github.crittscott.somestacks.util.SinglesCubeIdx;
import com.github.crittscott.somestacks.util.ViewRay;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.List;
import java.util.function.IntFunction;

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
    /**
     * The layout rotation of a new block, placed by a player or grown by automation, before anyone
     * rotates it; its cells are traced and shaped in this frame.
     */
    private static final int NEW_BLOCK_ROTATION = 0;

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
     * The collision a new Singles Stack at {@code pos} would have once it holds a player's first
     * deposit along {@code ray}, or null when that deposit would find no supported cell. Changes
     * nothing. The cell is the one {@link StackBlockEntity#depositTarget} picks in an empty block
     * at {@link #NEW_BLOCK_ROTATION}, supported by the same seam rule {@link #isSupported} applies
     * to the block growth would add.
     *
     * @param level the level the block would be placed in
     * @param pos the position of the new block
     * @param ray the player's view ray, which picks the cell of the first deposit
     * @return the block-local shape after the first deposit, or null when no supported cell is
     *     targeted
     */
    @Nullable
    public static VoxelShape firstDepositShape(Level level, BlockPos pos, ViewRay ray) {
        int slot =
                ray.lastEmptyBeforeOccupied(
                        SinglesStackBE.SLOTS,
                        null,
                        cell -> SinglesCubeIdx.GRID.worldBox(cell, NEW_BLOCK_ROTATION, pos));
        return slot >= 0
                        && SinglesCubeIdx.isSupported(
                                slot,
                                local -> false,
                                NEW_BLOCK_ROTATION,
                                SinglesStackBE.supportSeamBeneath(level, pos))
                ? SinglesCubeIdx.shapeFor(slot, NEW_BLOCK_ROTATION)
                : null;
    }

    /**
     * A cell is supported when the cell beneath it is occupied, which for a bottom layer means the
     * top-layer cell in the same visual column of the block below, and for the bottom block of all
     * means the world. A block growth would add has {@link #NEW_BLOCK_ROTATION}, as a player's own
     * placement does.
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
        return SinglesCubeIdx.shapeFor(slot, NEW_BLOCK_ROTATION);
    }

    /** The layout rotation of the block at {@code blockIndex}, or a headroom block's. */
    private int rotationOf(int blockIndex) {
        return blockIndex < blocks.size()
                ? blocks.get(blockIndex).getRotation()
                : NEW_BLOCK_ROTATION;
    }

    // Extraction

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
